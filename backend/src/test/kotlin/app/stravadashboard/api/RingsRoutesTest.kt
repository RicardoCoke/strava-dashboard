package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.config.LthrSetting
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.rings.RingDay
import app.stravadashboard.module
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRingDayRepository
import app.stravadashboard.persistence.ExposedWellnessRepository
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.testConfig
import app.stravadashboard.testsupport.wellnessDay
import app.stravadashboard.testsupport.xsrfToken
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// All data here is invented.
class RingsRoutesTest {
    private val now = Instant.parse("2026-11-09T10:00:00Z")
    private val today = LocalDate.of(2026, 11, 9)
    private val clock = Clock.fixed(now, TEST_ZONE)
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val garminRequests = mutableListOf<HttpRequestData>()

    private fun config(key: String? = "invented-key"): AppConfig =
        testConfig().copy(lthr = LthrSetting.Valid(Bpm(170)), garminApiKey = key)

    private fun app(
        config: AppConfig,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        val garmin =
            MockEngine { request ->
                garminRequests += request
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        application { module(config, clock, TEST_ZONE, garminEngine = garmin) }
        block()
    }

    private fun ApplicationTestBuilder.connectedBrowser(): HttpClient = browser()

    /** 3 baseline days and today: the RingsCalculatorTest recovery case plus strains. */
    private fun seed(config: AppConfig) =
        runBlocking {
            val database = DatabaseFactory.connect(config.dbPath)
            val wellness = (1L..3L).map { wellnessDay(today.minusDays(it), 50, 60.0) } + wellnessDay(today, 48, 66.0)
            ExposedWellnessRepository(database).replaceRange(today.minusDays(90), today, wellness, now)
            val rings = ExposedRingDayRepository(database)
            rings.upsert(today, RingDay(25_200, 12.94), now)
            rings.upsert(today.minusDays(1), RingDay(25_200, 14.0), now)
            rings.upsert(today.minusDays(2), RingDay(28_800, 10.0), now)
            rings.upsert(today.minusDays(3), RingDay(null, 9.0), now)
        }

    @Test
    fun `R7 - rings response shape and fill`() {
        val config = config()
        seed(config)
        app(config) {
            val browser = connectedBrowser()
            garminRequests.clear()
            val response = browser.get("/api/rings")
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(
                """{"date":"2026-11-09",""" +
                    """"sleep":{"percent":82,"fill":0.82,"deltaLabel":null},""" +
                    """"recovery":{"percent":75,"zone":"green","fill":0.75,"deltaLabel":null},""" +
                    """"strain":{"value":12.9,"fill":0.614,"deltaLabel":"+1.9 vs 30-day avg"}}""",
                response.bodyAsText(),
            )
            // R7 AC7.5: cache only, no external calls.
            assertTrue(garminRequests.isEmpty())
        }
    }

    @Test
    fun `R7 - no garmin key gives three nulls`() =
        app(config(key = null)) {
            val response = connectedBrowser().get("/api/rings")
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("""{"date":"2026-11-09","sleep":null,"recovery":null,"strain":null}""", response.bodyAsText())
        }

    @Test
    fun `R5 - history returns one entry per day ascending and today matches rings`() {
        val config = config()
        seed(config)
        app(config) {
            val browser = connectedBrowser()
            garminRequests.clear()
            val response = browser.get("/api/rings/history?days=7")
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            val dates = Regex(""""date":"([0-9-]+)"""").findAll(body).map { it.groupValues[1] }.toList()
            assertEquals((6L downTo 0L).map { today.minusDays(it).toString() }, dates)
            assertTrue(
                body.endsWith(
                    """{"date":"2026-11-09","sleepPercent":82,"recoveryPercent":75,"recoveryZone":"green",""" +
                        """"strain":12.9,"sick":null}],"sickPromptDate":null}""",
                ),
                body,
            )
            // A day with no row at all is all nulls, not zeros.
            assertTrue(
                """{"date":"2026-11-03","sleepPercent":null,"recoveryPercent":null,""" +
                    """"recoveryZone":null,"strain":null,"sick":null}""" in body,
            )
            assertEquals(30, Regex("\"date\"").findAll(browser.get("/api/rings/history?days=30").bodyAsText()).count())
            assertEquals(90, Regex("\"date\"").findAll(browser.get("/api/rings/history?days=90").bodyAsText()).count())
            // AC5.9: cache only, no external calls.
            assertTrue(garminRequests.isEmpty())
        }
    }

    @Test
    fun `R5 - invalid days gives 400`() =
        app(config()) {
            val browser = connectedBrowser()
            for (query in listOf("", "?days=14", "?days=0", "?days=abc")) {
                val response = browser.get("/api/rings/history$query")
                assertEquals(HttpStatusCode.BadRequest, response.status, query)
                assertEquals(
                    """{"error":"invalid_days","message":"days must be 7, 30 or 90."}""",
                    response.bodyAsText(),
                )
            }
        }

    @Test
    fun `R5 - no garmin key gives all nulls`() =
        app(config(key = null)) {
            val body = connectedBrowser().get("/api/rings/history?days=7").bodyAsText()
            assertEquals(
                7,
                Regex(
                    """"sleepPercent":null,"recoveryPercent":null,"recoveryZone":null,"strain":null""",
                ).findAll(body).count(),
            )
        }

    @Test
    fun `R4 - rings response unchanged by older rows`() {
        val config = config()
        seed(config)
        runBlocking {
            val database = DatabaseFactory.connect(config.dbPath)
            val old = (100L..119L).map { wellnessDay(today.minusDays(it), 40, 90.0) }
            ExposedWellnessRepository(database).replaceRange(today.minusDays(119), today.minusDays(100), old, now)
            val rings = ExposedRingDayRepository(database)
            (63L..92L).forEach { rings.upsert(today.minusDays(it), RingDay(10_000, 20.0), now) }
        }
        app(config) {
            assertEquals(
                """{"date":"2026-11-09",""" +
                    """"sleep":{"percent":82,"fill":0.82,"deltaLabel":null},""" +
                    """"recovery":{"percent":75,"zone":"green","fill":0.75,"deltaLabel":null},""" +
                    """"strain":{"value":12.9,"fill":0.614,"deltaLabel":"+1.9 vs 30-day avg"}}""",
                connectedBrowser().get("/api/rings").bodyAsText(),
            )
        }
    }

    /** Resting HR / HRV: a 30-day baseline of 50 / 60, then D−4, D−2, D−1 and today flagged, D−3 normal. */
    private fun seedSick(config: AppConfig) =
        runBlocking {
            val values =
                mapOf(7L to (50 to 60.0), 6L to (50 to 60.0), 5L to (50 to 60.0), 4L to (55 to 51.0)) +
                    mapOf(3L to (50 to 60.0), 2L to (57 to 48.0), 1L to (60 to 45.0), 0L to (62 to 42.0))
            val days = values.map { (back, v) -> wellnessDay(today.minusDays(back), v.first, v.second) }
            ExposedWellnessRepository(DatabaseFactory.connect(config.dbPath))
                .replaceRange(today.minusDays(7), today, days, now)
        }

    private suspend fun HttpClient.answerSick(
        body: String,
        withToken: Boolean = true,
    ): HttpResponse {
        val token = xsrfToken()
        return post("/api/rings/sick-days") {
            if (withToken) header(XSRF_HEADER, token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** Each day's `sick` value, by days back from today, and the prompt date. */
    private suspend fun HttpClient.sickMarks(): Pair<Map<Long, String>, String> {
        val body = get("/api/rings/history?days=7").bodyAsText()
        val marks =
            Regex(""""date":"([0-9-]+)"[^}]*"sick":(null|"[a-z]+")""").findAll(body).associate {
                today.toEpochDay() - LocalDate.parse(it.groupValues[1]).toEpochDay() to it.groupValues[2]
            }
        val prompt = requireNotNull(Regex(""""sickPromptDate":(null|"[0-9-]+")""").find(body)) { body }
        return marks to prompt.groupValues[1]
    }

    private fun answer(
        date: LocalDate,
        value: String,
    ) = """{"date":"$date","answer":"$value"}"""

    @Test
    fun `R4 - yes confirms the asked day and the run before it`() {
        val config = config()
        seedSick(config)
        app(config) {
            val browser = connectedBrowser()
            garminRequests.clear()
            val (before, prompt) = browser.sickMarks()
            assertEquals("\"$today\"", prompt)
            assertEquals(listOf(0L, 1L, 2L, 4L), before.filterValues { it == "\"possible\"" }.keys.sorted())

            assertEquals(HttpStatusCode.NoContent, browser.answerSick(answer(today, "yes")).status)

            val (after, promptAfter) = browser.sickMarks()
            assertEquals("null", promptAfter)
            assertEquals(listOf(0L, 1L, 2L), after.filterValues { it == "\"confirmed\"" }.keys.sorted())
            assertEquals("\"possible\"", after[4])
            assertEquals("null", after[3])
            // AC4.8: no external calls.
            assertTrue(garminRequests.isEmpty())
        }
    }

    @Test
    fun `R4 - no removes the band and dismissed keeps possible, both for the asked day only`() {
        for ((value, mark) in listOf("no" to "null", "dismissed" to "\"possible\"")) {
            val config = config()
            seedSick(config)
            app(config) {
                val browser = connectedBrowser()
                assertEquals(HttpStatusCode.NoContent, browser.answerSick(answer(today, value)).status)
                val (marks, prompt) = browser.sickMarks()
                assertEquals(mark, marks[0], value)
                assertEquals("\"possible\"", marks[1], value)
                assertEquals("null", prompt, value)
            }
        }
    }

    @Test
    fun `R4 - a day not being asked about gives 409`() {
        val config = config()
        seedSick(config)
        app(config) {
            val browser = connectedBrowser()
            val response = browser.answerSick(answer(today.minusDays(1), "yes"))
            assertEquals(HttpStatusCode.Conflict, response.status)
            assertEquals(
                """{"error":"sick_day_not_asked","message":"This day is not being asked about."}""",
                response.bodyAsText(),
            )
            assertEquals(HttpStatusCode.NoContent, browser.answerSick(answer(today, "yes")).status)
            assertEquals(HttpStatusCode.Conflict, browser.answerSick(answer(today, "no")).status)
        }
        app(config(key = null)) {
            assertEquals(HttpStatusCode.Conflict, connectedBrowser().answerSick(answer(today, "yes")).status)
        }
    }

    @Test
    fun `R4 - invalid body gives 400 and stores nothing`() {
        val config = config()
        seedSick(config)
        app(config) {
            val browser = connectedBrowser()
            val bodies =
                listOf(
                    "not json",
                    """{"date":"$today"}""",
                    answer(today, "Yes"),
                    """{"date":"9 Nov","answer":"yes"}""",
                )
            for (body in bodies) {
                val response = browser.answerSick(body)
                assertEquals(HttpStatusCode.BadRequest, response.status, body)
                assertEquals(
                    """{"error":"invalid_sick_answer",""" +
                        """"message":"date must be YYYY-MM-DD and answer yes, no or dismissed."}""",
                    response.bodyAsText(),
                )
            }
            assertEquals("\"$today\"", browser.sickMarks().second)
        }
    }

    @Test
    fun `R3 - history adds sick and sickPromptDate for every range`() {
        val config = config()
        seedSick(config)
        app(config) {
            val browser = connectedBrowser()
            for (days in listOf(7, 30, 90)) {
                val body = browser.get("/api/rings/history?days=$days").bodyAsText()
                assertTrue(body.endsWith("""],"sickPromptDate":"$today"}"""), "days=$days")
                assertEquals(days, Regex(""""sick":""").findAll(body).count(), "days=$days")
            }
        }
    }

    @Test
    fun `R3 - no garmin key gives no flags and no prompt`() {
        val config = config(key = null)
        seedSick(config)
        app(config) {
            val body = connectedBrowser().get("/api/rings/history?days=7").bodyAsText()
            assertEquals(7, Regex(""""sick":null""").findAll(body).count(), body)
            assertTrue(body.endsWith(""","sickPromptDate":null}"""), body)
        }
    }

    @Test
    fun `R9 - rings and history numbers unchanged by answers`() {
        val config = config()
        seed(config)
        seedSick(config)
        val sickFields = Regex(""","sick":(null|"[a-z]+")|,"sickPromptDate":(null|"[0-9-]+")""")
        app(config) {
            val browser = connectedBrowser()
            val rings = browser.get("/api/rings").bodyAsText()
            val history = browser.get("/api/rings/history?days=90").bodyAsText()

            assertEquals(HttpStatusCode.NoContent, browser.answerSick(answer(today, "yes")).status)

            assertEquals(rings, browser.get("/api/rings").bodyAsText())
            val after = browser.get("/api/rings/history?days=90").bodyAsText()
            assertTrue("\"confirmed\"" in after)
            assertEquals(history.replace(sickFields, ""), after.replace(sickFields, ""))
        }
    }

    @Test
    fun `R4 - missing or wrong xsrf token gives 403 before the body is read`() {
        val config = config()
        seedSick(config)
        app(config) {
            val browser = connectedBrowser()
            assertEquals(HttpStatusCode.Forbidden, browser.answerSick(answer(today, "yes"), withToken = false).status)
            assertEquals(HttpStatusCode.Forbidden, browser.answerSick("not json", withToken = false).status)
            browser.xsrfToken()
            val wrong =
                browser.post("/api/rings/sick-days") {
                    header(XSRF_HEADER, "invented-wrong-token")
                    contentType(ContentType.Application.Json)
                    setBody(answer(today, "yes"))
                }
            assertEquals(HttpStatusCode.Forbidden, wrong.status)
            assertEquals("\"$today\"", browser.sickMarks().second)
        }
    }
}
