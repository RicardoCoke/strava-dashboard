package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.domain.weight.WeightPolicy
import app.stravadashboard.module
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.testConfig
import app.stravadashboard.testsupport.weighIn
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// All weights here are invented. Today is Wednesday 2026-12-09.
class WeightRoutesTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val clock = Clock.fixed(now, TEST_ZONE)
    private val garminRequests = mutableListOf<HttpRequestData>()

    private fun app(
        config: AppConfig,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        val garmin =
            MockEngine { request ->
                garminRequests += request
                respond("", HttpStatusCode.NoContent)
            }
        application { module(config, clock, TEST_ZONE, garminEngine = garmin) }
        block()
    }

    private fun body(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `R6 - weight response shape`() {
        val config = testConfig().copy(garminApiKey = "invented-key")
        runBlocking {
            ExposedWeightRepository(DatabaseFactory.connect(config.dbPath)).replaceRange(
                WEIGHT_TODAY.minusDays(120),
                WEIGHT_TODAY,
                listOf(weighIn(8, 82.82), weighIn(4, 82.9), weighIn(1, 82.38), weighIn(0, 82.54)),
                now,
            )
        }
        app(config) {
            val browser = browser()
            garminRequests.clear()
            val response = browser.get("/api/weight?days=7")
            assertEquals(HttpStatusCode.OK, response.status)
            val json = body(response.bodyAsText())
            assertEquals(setOf("days", "weeks", "withings"), json.keys)
            assertEquals(JsonNull, json["withings"])
            val days = json.getValue("days").jsonArray.map { it.jsonObject }
            assertEquals(21, days.size)
            assertEquals("2026-12-03", days.first()["date"].toString().trim('"'))
            val today = days.single { it["date"].toString() == "\"2026-12-09\"" }
            assertEquals(setOf("date", "weightKg", "trendKg", "bandLowerKg", "bandUpperKg"), today.keys)
            assertEquals("82.5", today["weightKg"].toString())
            // (82.38 + 82.54) / 2 over today - 3 to today, rounded to 2 decimals.
            assertEquals("82.46", today["trendKg"].toString())
            assertEquals(JsonNull, today["bandLowerKg"])
            assertEquals(
                """[{"weekStart":"2026-12-07","weekEnd":"2026-12-13",""" +
                    """"averageKg":82.5,"changeKg":-0.4,"inProgress":true},""" +
                    """{"weekStart":"2026-11-30","weekEnd":"2026-12-06",""" +
                    """"averageKg":82.9,"changeKg":null,"inProgress":false}]""",
                json.getValue("weeks").toString(),
            )
            assertTrue(garminRequests.isEmpty())
        }
    }

    @Test
    fun `R6 - invalid days gives 400`() =
        app(testConfig()) {
            for (query in listOf("", "?days=14", "?days=0", "?days=abc")) {
                val response = browser().get("/api/weight$query")
                assertEquals(HttpStatusCode.BadRequest, response.status, query)
                assertEquals(
                    """{"error":"invalid_days","message":"days must be 7, 30, 60 or 90."}""",
                    response.bodyAsText(),
                )
            }
            WeightPolicy.RANGES.forEach {
                assertEquals(
                    HttpStatusCode.OK,
                    browser().get("/api/weight?days=$it").status,
                )
            }
        }

    @Test
    fun `R6 - no weigh-ins gives nulls`() =
        app(testConfig().copy(garminApiKey = null)) {
            val json = body(browser().get("/api/weight?days=90").bodyAsText())
            val days = json.getValue("days").jsonArray.map { it.jsonObject }
            assertEquals(104, days.size)
            days.forEach { day -> assertTrue(day.filterKeys { it != "date" }.values.all { it == JsonNull }, "$day") }
            val weeks = json.getValue("weeks").jsonArray.map { it.jsonObject }
            assertEquals(14, weeks.size)
            weeks.forEach { assertEquals(JsonNull, it["averageKg"]) }
            assertTrue(garminRequests.isEmpty())
        }
}
