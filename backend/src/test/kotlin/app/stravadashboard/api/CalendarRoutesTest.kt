package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.config.LthrSetting
import app.stravadashboard.config.WeatherLocation
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.ports.ActivityDetail
import app.stravadashboard.module
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRunRepository
import app.stravadashboard.testsupport.FakePlanSource
import app.stravadashboard.testsupport.GARMIN_LIST_PATH
import app.stravadashboard.testsupport.GarminFake
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.summary
import app.stravadashboard.testsupport.testConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

// All run data here is invented. Today is Wednesday 2026-12-09; LTHR 175 gives easy < 153, subT 153-175.
class CalendarRoutesTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val clock = Clock.fixed(now, TEST_ZONE)
    private val garmin = GarminFake()
    private val weatherRequests = mutableListOf<HttpRequestData>()

    private fun config(lthr: LthrSetting = LthrSetting.Valid(Bpm(175))): AppConfig =
        testConfig().copy(lthr = lthr, weatherHome = WeatherLocation(10.5, 20.5))

    private fun app(
        config: AppConfig,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        val weather =
            MockEngine { request ->
                weatherRequests += request
                respond("{}", HttpStatusCode.OK)
            }
        application {
            module(config, clock, TEST_ZONE, FakePlanSource(), garminEngine = garmin.engine, weatherEngine = weather)
        }
        block()
    }

    /** Runs at 07:00 UTC on each date, with the given histogram (bpm to seconds) and moving time. */
    private fun seed(
        config: AppConfig,
        vararg runs: Triple<String, Map<Int, Int>, Int>,
    ) = runBlocking {
        val repository = ExposedRunRepository(DatabaseFactory.connect(config.dbPath))
        runs.forEachIndexed { i, (date, histogram, moving) ->
            val id = ActivityId(100L + i)
            repository.upsertSummaries(
                listOf(summary(id.value, Instant.parse("${date}T07:00:00Z"), name = "Run $i", heartRate = 141.5)),
            )
            repository.saveDetail(id, ActivityDetail(null, emptyList(), Seconds(moving)), now)
            repository.saveHrHistogram(id, HrHistogramResult(HrHistogramStatus.COMPUTED, HrHistogram(histogram)), now)
        }
    }

    private suspend fun HttpResponse.json(): JsonObject = Json.parseToJsonElement(bodyAsText()).jsonObject

    private fun JsonObject.week(start: String): JsonObject =
        getValue("weeks").jsonArray.map { it.jsonObject }.single {
            it.getValue("weekStart").jsonPrimitive.content ==
                start
        }

    private fun JsonObject.totals(start: String): JsonObject = week(start).getValue("totals").jsonObject

    private fun keys(names: String): Set<String> = names.split(" ").toSet()

    @Test
    fun `R2 - invalid weeks gives 400`() =
        app(config()) {
            listOf("", "?weeks=0", "?weeks=53", "?weeks=abc", "?weeks=1.5").forEach { query ->
                val response = browser().get("/api/calendar$query")
                assertEquals(HttpStatusCode.BadRequest, response.status, query)
                assertEquals(
                    """{"error":"invalid_weeks","message":"weeks must be a whole number from 1 to 52."}""",
                    response.bodyAsText(),
                )
            }
        }

    @Test
    fun `R2 - calendar JSON has the exact field set`() {
        val config = config()
        seed(config, Triple("2026-12-08", mapOf(140 to 1800, 160 to 1100, 180 to 110), 3010))
        app(config) {
            val body = browser().get("/api/calendar?weeks=1").json()

            assertEquals(keys("hasOlder weeks"), body.keys)
            assertEquals(
                listOf("2026-12-14", "2026-12-07"),
                body.getValue("weeks").jsonArray.map {
                    it.jsonObject
                        .getValue("weekStart")
                        .jsonPrimitive.content
                },
            )
            val current = body.week("2026-12-07")
            assertEquals(keys("weekStart weekEnd kind totals days"), current.keys)
            assertEquals("2026-12-13", current.getValue("weekEnd").jsonPrimitive.content)
            assertEquals(JsonNull, body.week("2026-12-14").getValue("totals"))
            assertEquals(
                keys("movingTimeSeconds distanceKm load elevationGainMeters fitness fatigue form") +
                    keys("rampPercent rampWarning zoneMix"),
                current.getValue("totals").jsonObject.keys,
            )
            val day = current.getValue("days").jsonArray[1].jsonObject
            assertEquals(keys("date isToday runs"), day.keys)
            assertEquals(
                Json.parseToJsonElement(
                    """{"id":100,"name":"Run 0","movingTimeSeconds":3010,"distanceKm":10.0,"averageHeartRateBpm":142,
                       "paceSecondsPerKm":301,"gapSecondsPerKm":null,"load":72.2,
                       "zoneSeconds":{"easy":1800,"subt":1100,"hard":110}}""",
                ),
                day.getValue("runs").jsonArray.single(),
            )
        }
    }

    @Test
    fun `R7 - week load, FFF and ramp match training load endpoint`() {
        val config = config()
        seed(
            config,
            Triple("2026-11-24", mapOf(140 to 3000), 3000),
            Triple("2026-11-30", mapOf(140 to 2400, 170 to 600), 3000),
            Triple("2026-12-03", mapOf(150 to 3600), 3600),
            Triple("2026-12-07", mapOf(160 to 3000, 180 to 300), 3300),
            Triple("2026-12-09", mapOf(140 to 2000), 2000),
        )
        app(config) {
            val browser = browser()
            val load = browser.get("/api/training-load").json()
            val calendar = browser.get("/api/calendar?weeks=12").json()
            val ramp = load.getValue("ramp").jsonObject
            val latest = load.getValue("latest").jsonObject
            val lastSunday =
                load.getValue("days").jsonArray.map { it.jsonObject }.single {
                    it.getValue("date").jsonPrimitive.content ==
                        "2026-12-06"
                }

            fun same(
                totals: JsonObject,
                week: JsonObject,
                day: JsonObject,
            ) {
                assertEquals(week.getValue("load"), totals.getValue("load"))
                assertEquals(week.getValue("changePercent"), totals.getValue("rampPercent"))
                assertEquals(week.getValue("warning"), totals.getValue("rampWarning"))
                listOf(
                    "fitness",
                    "fatigue",
                    "form",
                ).forEach { assertEquals<JsonElement>(day.getValue(it), totals.getValue(it), it) }
            }
            same(calendar.totals("2026-12-07"), ramp.getValue("thisWeek").jsonObject, latest)
            same(calendar.totals("2026-11-30"), ramp.getValue("lastWeek").jsonObject, lastSunday)
        }
    }

    @Test
    fun `R2 - calendar makes no external calls`() =
        app(config()) {
            assertEquals(HttpStatusCode.OK, browser().get("/api/calendar?weeks=12").status)
            assertEquals(0, garmin.requests.count { it.url.encodedPath == GARMIN_LIST_PATH })
            assertEquals(emptyList(), weatherRequests)
        }

    @Test
    fun `R7 - no LTHR gives null loads and still 200`() {
        val config = config(LthrSetting.NotConfigured)
        seed(config, Triple("2026-12-08", mapOf(140 to 1800), 1800))
        app(config) {
            val response = browser().get("/api/calendar?weeks=1")
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.json()
            val totals = body.totals("2026-12-07")
            listOf("load", "fitness", "fatigue", "form", "rampPercent", "zoneMix").forEach {
                assertEquals<JsonElement>(JsonNull, totals.getValue(it), it)
            }
            assertEquals(
                1800,
                totals
                    .getValue("movingTimeSeconds")
                    .jsonPrimitive.content
                    .toInt(),
            )
            val run =
                body
                    .week(
                        "2026-12-07",
                    ).getValue("days")
                    .jsonArray[1]
                    .jsonObject
                    .getValue("runs")
                    .jsonArray
                    .single()
                    .jsonObject
            assertEquals<JsonElement>(JsonNull, run.getValue("load"))
            assertEquals<JsonElement>(JsonNull, run.getValue("zoneSeconds"))
        }
    }
}
