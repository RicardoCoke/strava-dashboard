package app.stravadashboard.withings

import app.stravadashboard.domain.weight.WeightSync
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.httpClient
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.persistence.ExposedWithingsLinkRepository
import app.stravadashboard.testsupport.FakeWeightSource
import app.stravadashboard.testsupport.Handler
import app.stravadashboard.testsupport.MutableClock
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.WITHINGS_SETTINGS
import app.stravadashboard.testsupport.WithingsFake
import app.stravadashboard.testsupport.WithingsFake.Answer
import app.stravadashboard.testsupport.measureGroup
import app.stravadashboard.testsupport.measuresJson
import app.stravadashboard.testsupport.statusJson
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.tokenJson
import app.stravadashboard.testsupport.weighIn
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All codes, states, tokens and weights here are invented. Now is Wednesday 2026-12-09T10:00:00Z, the zone UTC.
class WithingsConnectorTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val clock = MutableClock(now)
    private val database = DatabaseFactory.connect(tempDbPath())
    private val weights = ExposedWeightRepository(database)
    private val links = ExposedWithingsLinkRepository(database)
    private val fake = WithingsFake()
    private val garmin = FakeWeightSource()
    private val client = WithingsClient(httpClient(fake.engine, decodesJson = false), WITHINGS_SETTINGS, clock)
    private val sync =
        WeightSync(WithingsWeightSource(client, links, garmin, clock, TEST_ZONE), weights, clock, TEST_ZONE)
    private val connector = WithingsConnector(client, links, sync, clock, TEST_ZONE)
    private val garminDay = Instant.parse("2026-12-08T07:00:00Z")

    /** Garmin weigh-ins from before connecting, with a last success. */
    private fun seedGarmin() =
        runBlocking {
            weights.replaceRange(WEIGHT_TODAY.minusDays(10), WEIGHT_TODAY, listOf(weighIn(1, 90.0)), garminDay)
            weights.saveLastSuccessAt(garminDay)
        }

    private fun start(): String = requireNotNull(Url(connector.start()).parameters["state"])

    private fun finish(
        state: String?,
        code: String? = "invented-code",
        error: String? = null,
    ) = runBlocking { connector.finish(code, state, error) }

    private fun stored(): Map<LocalDate, Double> =
        runBlocking {
            weights.findBetween(WEIGHT_TODAY.minusDays(200), WEIGHT_TODAY).associate { it.date to it.weight.value }
        }

    private fun assertUnchanged(case: String) =
        runBlocking {
            assertEquals(mapOf(WEIGHT_TODAY.minusDays(1) to 90.0), stored(), case)
            assertEquals(garminDay, weights.lastSuccessAt(), case)
            assertNull(links.get(), case)
        }

    @Test
    fun `R2 - each connect makes a new state and only the latest is pending`() {
        val first = start()
        val second = start()
        assertNotEquals(first, second)
        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(second), second)
        finish(first)
        assertTrue(fake.calls.isEmpty())
        finish(second)
        assertTrue(fake.calls.isEmpty(), "the first callback used up the pending state")
    }

    @Test
    fun `R3 - bad, old, reused state or denied access changes nothing`() {
        seedGarmin()
        finish("invented-state")
        assertUnchanged("no pending state")
        start()
        finish("invented-state")
        assertUnchanged("a different state")
        start().let {
            clock.advance(Duration.ofMinutes(10))
            finish(it)
        }
        assertUnchanged("10 minutes old")
        clock.now = now
        start().let {
            finish(it, error = "access_denied")
            assertUnchanged("denied")
            finish(it)
        }
        assertUnchanged("already used")
        finish(start(), code = null)
        assertUnchanged("no code")
        finish(start(), code = "")
        assertUnchanged("empty code")
        finish(null)
        assertUnchanged("no state")
        assertTrue(fake.calls.isEmpty())
    }

    @Test
    fun `R3 - rejected or failed exchange changes nothing`() {
        seedGarmin()
        val answers =
            listOf(
                Answer(statusJson(401)),
                Answer(statusJson(503)),
                Answer(statusJson(601)),
                Answer(statusJson(2555)),
                Answer("""{"status":0,"body":{"access_token":"invented-access-1","expires_in":10800}}"""),
                Answer(tokenJson("invented-access-1", "invented-refresh-1", expiresIn = 0)),
                Answer("", HttpStatusCode.InternalServerError),
                Answer("not json"),
            )
        for (answer in answers) {
            fake.token = { answer }
            finish(start())
            assertUnchanged(answer.body)
        }
        fake.token = { throw IOException("invented timeout") }
        finish(start())
        assertUnchanged("timeout")
        assertEquals(answers.size + 1, fake.tokenCalls.size)
        assertTrue(fake.measureCalls.isEmpty())
    }

    @Test
    fun `R3 - failed refill keeps the link and leaves the back-fill to the next refresh`() {
        val failures =
            listOf<Handler>(
                { Answer(statusJson(2555)) },
                { Answer(statusJson(601)) },
                { error("invented unexpected failure") },
            )
        for (failure in failures) {
            seedGarmin()
            fake.measures = failure
            finish(start())
            runBlocking {
                assertEquals(emptyMap(), stored())
                assertNull(weights.lastSuccessAt())
                assertEquals(
                    WithingsLink.Connected(
                        WithingsTokens(
                            "invented-access-1",
                            "invented-refresh-1",
                            Instant.parse("2026-12-09T13:00:00Z"),
                        ),
                    ),
                    links.get(),
                )
            }
        }
        // The next refresh back-fills 120 days from Withings.
        fake.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300))) }
        fake.calls.clear()
        runBlocking { sync.refresh(WEIGHT_TODAY) }
        assertEquals("1786406400", fake.measureCalls.single().form["startdate"])
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), stored())
        assertTrue(garmin.ranges.isEmpty())
    }

    @Test
    fun `R3 - reconnect clears and refills again`() {
        fake.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300))) }
        finish(start())
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), stored())

        for (before in listOf("connected", "disconnected")) {
            if (before == "disconnected") runBlocking { links.disconnect() }
            fake.token = { Answer(tokenJson("invented-access-$before", "invented-refresh-$before")) }
            fake.measures = { Answer(measuresJson(measureGroup(1796623200, 81_000))) }
            finish(start())
            assertEquals(mapOf(LocalDate.of(2026, 12, 7) to 81.0), stored(), before)
            val link = runBlocking { links.get() } as WithingsLink.Connected
            assertEquals("invented-access-$before", link.tokens.accessToken)
        }
        assertTrue(garmin.ranges.isEmpty())
    }
}
