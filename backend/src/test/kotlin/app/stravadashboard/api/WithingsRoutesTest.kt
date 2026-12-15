package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.module
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.persistence.ExposedWithingsLinkRepository
import app.stravadashboard.testsupport.GarminFake
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.WITHINGS_SETTINGS
import app.stravadashboard.testsupport.WithingsFake
import app.stravadashboard.testsupport.WithingsFake.Answer
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.captureLogs
import app.stravadashboard.testsupport.measureGroup
import app.stravadashboard.testsupport.measuresJson
import app.stravadashboard.testsupport.statusJson
import app.stravadashboard.testsupport.testConfig
import app.stravadashboard.testsupport.weighIn
import app.stravadashboard.testsupport.xsrfToken
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// All ids, secrets, codes, states, tokens and weights here are invented. Today is Wednesday 2026-12-09.
class WithingsRoutesTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val clock = Clock.fixed(now, TEST_ZONE)
    private val withings = WithingsFake()
    private val garmin = GarminFake()
    private val config = testConfig().copy(withings = WITHINGS_SETTINGS)
    private val database = DatabaseFactory.connect(config.dbPath)
    private val weights = ExposedWeightRepository(database)
    private val links = ExposedWithingsLinkRepository(database)
    private val tokens =
        WithingsTokens("invented-access-1", "invented-refresh-1", Instant.parse("2026-12-09T13:00:00Z"))

    private fun app(
        appConfig: AppConfig = config,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            module(
                appConfig,
                clock,
                TEST_ZONE,
                garminEngine = garmin.engine,
                withingsEngine = withings.engine,
            )
        }
        block()
    }

    private fun HttpResponse.location(): Url = Url(requireNotNull(headers[HttpHeaders.Location]))

    private fun stored(): Map<LocalDate, Double> =
        runBlocking {
            weights.findBetween(WEIGHT_TODAY.minusDays(200), WEIGHT_TODAY).associate { it.date to it.weight.value }
        }

    private val garminWeightCalls get() = garmin.requests.filter { "weight" in it.url.encodedPath }

    @Test
    fun `R2 - connect redirects to withings consent with a fresh state`() =
        app {
            val response = browser().get("/api/withings/connect")
            assertEquals(HttpStatusCode.Found, response.status)
            assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
            val location = response.location()
            assertEquals(
                "https://account.withings.com/oauth2_user/authorize2",
                location.toString().substringBefore('?'),
            )
            val state = requireNotNull(location.parameters["state"])
            assertEquals(
                mapOf(
                    "response_type" to "code",
                    "client_id" to "invented-id",
                    "scope" to "user.metrics",
                    "redirect_uri" to "http://192.0.2.10:8080/api/withings/callback",
                    "state" to state,
                ),
                location.parameters.names().associateWith { location.parameters[it] },
            )
            assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(state), state)
            assertTrue(withings.calls.isEmpty())
        }

    @Test
    fun `R2 - withings routes 404 when not configured or for marina`() {
        for (appConfig in listOf(testConfig(), config)) {
            app(appConfig) {
                for (path in listOf("/api/withings/connect", "/api/withings/callback?code=c&state=s")) {
                    val person = if (appConfig.withings == null) "ricardo" else "marina"
                    val response = browser().get(path) { header("X-Person", person) }
                    assertEquals(HttpStatusCode.NotFound, response.status, "$person $path")
                }
            }
        }
        assertTrue(withings.calls.isEmpty())
        runBlocking { assertTrue(links.get() == null) }
    }

    @Test
    fun `R2 - connect logs no state or consent url`() {
        var state = ""
        val logs =
            captureLogs {
                app { state = requireNotNull(browser().get("/api/withings/connect").location().parameters["state"]) }
            }
        assertTrue("302 Found: GET - /api/withings/connect" in logs, logs)
        for (secret in listOf(state, "invented-id", "account.withings.com")) {
            assertFalse(secret in logs, "$secret in $logs")
        }
    }

    @Test
    fun `R3 - callback exchanges code, switches source and refills 120 days`() {
        runBlocking {
            weights.replaceRange(WEIGHT_TODAY.minusDays(10), WEIGHT_TODAY, listOf(weighIn(1, 90.0)), now)
            weights.saveLastSuccessAt(now.minusSeconds(3600))
        }
        withings.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300))) }
        app {
            val browser = browser()
            val state = browser.get("/api/withings/connect").location().parameters["state"]
            val response = browser.get("/api/withings/callback?code=invented-code&state=$state")

            assertEquals(HttpStatusCode.Found, response.status)
            assertEquals("/weight", response.headers[HttpHeaders.Location])
            assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
            val (exchange, refill) = withings.calls
            assertEquals("https://wbsapi.withings.net/v2/oauth2", exchange.url)
            assertEquals(
                mapOf(
                    "action" to "requesttoken",
                    "grant_type" to "authorization_code",
                    "client_id" to "invented-id",
                    "client_secret" to "invented-secret",
                    "code" to "invented-code",
                    "redirect_uri" to "http://192.0.2.10:8080/api/withings/callback",
                ),
                exchange.form,
            )
            assertEquals("1786406400" to "1796860799", refill.form["startdate"] to refill.form["enddate"])
            assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), stored())
            assertEquals(now, weights.lastSuccessAt())
            assertEquals(WithingsLink.Connected(tokens), links.get())
            assertTrue(garminWeightCalls.isEmpty())
        }
    }

    @Test
    fun `R3 - callback logs one result line and no code, state, token or weight`() {
        withings.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300))) }
        val states = mutableListOf<String>()
        val logs =
            captureLogs {
                app {
                    val browser = browser()
                    for (code in listOf("invented-code", "invented-code-2")) {
                        val state = requireNotNull(browser.get("/api/withings/connect").location().parameters["state"])
                        states += state
                        browser.get("/api/withings/callback?code=$code&state=$state")
                    }
                    browser.get("/api/withings/callback?code=invented-code-3&state=${states.first()}")
                }
            }
        val results = logs.lines().filter { "Withings connect finished" in it }
        assertEquals(
            listOf("CONNECTED", "CONNECTED", "STATE_INVALID").map { "Withings connect finished: result=$it" },
            results,
        )
        val secrets = states + listOf("invented-code", "invented-access", "invented-refresh", "invented-secret")
        for (secret in secrets + listOf("account.withings.com", "82.3", "2026-", "1796")) {
            assertFalse(secret in logs, "$secret in $logs")
        }
    }

    @Test
    fun `R8 - withings status per link state`() {
        fun status(appConfig: AppConfig = config): Any? {
            var withingsStatus: Any? = null
            app(appConfig) {
                val body = Json.parseToJsonElement(browser().get("/api/weight?days=7").bodyAsText()).jsonObject
                assertEquals(setOf("days", "weeks", "withings"), body.keys)
                withingsStatus = body.getValue("withings")
            }
            return withingsStatus
        }
        assertEquals(JsonNull, status(testConfig()))
        assertEquals(JsonPrimitive("notConnected"), status())
        runBlocking { links.save(tokens) }
        assertEquals(JsonPrimitive("connected"), status())
        runBlocking { links.disconnect() }
        assertEquals(JsonPrimitive("disconnected"), status())
    }

    @Test
    fun `R8 - disconnected still serves cached weigh-ins`() {
        runBlocking {
            weights.replaceRange(WEIGHT_TODAY, WEIGHT_TODAY, listOf(weighIn(0, 82.4)), now)
            links.disconnect()
        }
        app {
            val body = Json.parseToJsonElement(browser().get("/api/weight?days=7").bodyAsText()).jsonObject
            val today =
                body.getValue("days").jsonArray.map { it.jsonObject }.single {
                    it["date"] ==
                        JsonPrimitive("2026-12-09")
                }
            assertEquals(JsonPrimitive(82.4), today["weightKg"])
        }
    }

    @Test
    fun `R8 - weight reads sqlite only and never returns tokens`() {
        runBlocking { links.save(tokens) }
        app {
            val browser = browser()
            garmin.requests.clear()
            for (days in listOf(7, 30, 60, 90)) {
                val body = browser.get("/api/weight?days=$days").bodyAsText()
                for (secret in listOf("invented-access-1", "invented-refresh-1", "1796", "13:00", "invented-user")) {
                    assertFalse(secret in body, "$secret in $body")
                }
            }
            assertTrue(withings.calls.isEmpty())
            assertTrue(garmin.requests.isEmpty())
        }
    }

    /** A weigh-in from yesterday, synced then, and a link whose access token expires at [expiresAt]. */
    private fun seedLinked(expiresAt: Instant = tokens.accessExpiresAt) =
        runBlocking {
            weights.replaceRange(WEIGHT_TODAY.minusDays(1), WEIGHT_TODAY, listOf(weighIn(1, 82.9)), now)
            weights.saveLastSuccessAt(lastSync)
            links.save(tokens.copy(accessExpiresAt = expiresAt))
        }

    private val lastSync = Instant.parse("2026-12-08T07:00:00Z")
    private val yesterdayOnly = mapOf(LocalDate.of(2026, 12, 8) to 82.9)
    private val notConnected = """{"error":"withings_not_connected","message":"Withings is not connected."}"""

    private suspend fun HttpClient.resync(person: String = "ricardo"): HttpResponse {
        val token = xsrfToken()
        return post("/api/withings/sync") {
            header(XSRF_HEADER, token)
            header("X-Person", person)
        }
    }

    @Test
    fun `034 R1 - sync fetches now, also right after a success, and never calls garmin`() {
        seedLinked()
        withings.measures = { Answer(measuresJson(measureGroup(1796796000, 82_300))) }
        app {
            val browser = browser()
            val response = browser.resync()
            assertEquals(HttpStatusCode.NoContent, response.status)
            assertEquals("", response.bodyAsText())
            val form = withings.calls.single().form
            assertEquals("1796169600" to "1796860799", form["startdate"] to form["enddate"])
            assertEquals(82.3, stored()[WEIGHT_TODAY])
            assertEquals(now, weights.lastSuccessAt())

            assertEquals(HttpStatusCode.NoContent, browser.resync().status)
            assertEquals(2, withings.measureCalls.size)
            assertTrue(garmin.requests.isEmpty())
        }
    }

    @Test
    fun `034 R2 - failed sync is 503 and keeps weigh-ins and link`() {
        seedLinked()
        app {
            val browser = browser()
            val failures =
                listOf<() -> Answer>(
                    { Answer(statusJson(2555)) },
                    { Answer(statusJson(601)) },
                    { Answer("", HttpStatusCode.InternalServerError) },
                    { throw IOException("invented network error") },
                )
            for (failure in failures) {
                withings.measures = { failure() }
                val response = browser.resync()
                assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
                assertEquals(
                    """{"error":"withings_unavailable","message":"Couldn't sync with Withings."}""",
                    response.bodyAsText(),
                )
            }
            assertEquals(failures.size, withings.measureCalls.size)
            assertEquals(yesterdayOnly, stored())
            assertEquals(lastSync, weights.lastSuccessAt())
            assertEquals(WithingsLink.Connected(tokens), links.get())
        }
    }

    @Test
    fun `034 R2 - rejected tokens or no link is 409`() {
        app {
            val unlinked = browser().resync()
            assertEquals(HttpStatusCode.Conflict to notConnected, unlinked.status to unlinked.bodyAsText())
            assertTrue(withings.calls.isEmpty())

            seedLinked(expiresAt = now.minusSeconds(60))
            withings.token = { Answer(statusJson(401)) }
            val rejected = browser().resync()
            assertEquals(HttpStatusCode.Conflict to notConnected, rejected.status to rejected.bodyAsText())
            assertEquals(WithingsLink.Disconnected, links.get())
            assertEquals(yesterdayOnly, stored())

            withings.calls.clear()
            assertEquals(HttpStatusCode.Conflict, browser().resync().status)
            assertTrue(withings.calls.isEmpty())
            assertTrue(garmin.requests.isEmpty())
        }
    }

    @Test
    fun `034 R3 - sync is 404 for marina or when not configured`() {
        seedLinked()
        app { assertEquals(HttpStatusCode.NotFound, browser().resync("marina").status) }
        app(testConfig()) { assertEquals(HttpStatusCode.NotFound, browser().resync().status) }
        assertTrue(withings.calls.isEmpty())
    }

    @Test
    fun `034 R3 - sync needs the xsrf token`() {
        seedLinked()
        app {
            val browser = browser()
            browser.xsrfToken()
            for (token in listOf(null, "invented-wrong-token")) {
                val response = browser.post("/api/withings/sync") { token?.let { header(XSRF_HEADER, it) } }
                assertEquals(HttpStatusCode.Forbidden, response.status)
                assertTrue("xsrf_invalid" in response.bodyAsText())
            }
            assertTrue(withings.calls.isEmpty())
        }
    }

    @Test
    fun `034 R3 - sync logs no tokens, weights or dates`() {
        seedLinked()
        val statuses = mutableListOf<HttpStatusCode>()
        val logs =
            captureLogs {
                app {
                    val browser = browser()
                    withings.measures = { Answer(measuresJson(measureGroup(1796796000, 82_300))) }
                    statuses += browser.resync().status
                    withings.measures = { Answer(statusJson(2555)) }
                    statuses += browser.resync().status
                    links.save(tokens.copy(accessExpiresAt = now.minusSeconds(60)))
                    withings.token = { Answer(statusJson(401)) }
                    statuses += browser.resync().status
                }
            }
        assertEquals(
            listOf(HttpStatusCode.NoContent, HttpStatusCode.ServiceUnavailable, HttpStatusCode.Conflict),
            statuses,
        )
        assertTrue("Weight refresh finished" in logs, logs)
        for (secret in listOf("invented-", "82.3", "82300", "82.9", "2026-", "1796")) {
            assertFalse(secret in logs, "$secret in $logs")
        }
    }
}
