package app.stravadashboard.withings

import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.httpClient
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWithingsLinkRepository
import app.stravadashboard.testsupport.FakeWeightSource
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WITHINGS_SETTINGS
import app.stravadashboard.testsupport.WithingsFake
import app.stravadashboard.testsupport.WithingsFake.Answer
import app.stravadashboard.testsupport.captureLogs
import app.stravadashboard.testsupport.fixedClock
import app.stravadashboard.testsupport.measureGroup
import app.stravadashboard.testsupport.measuresJson
import app.stravadashboard.testsupport.statusJson
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.tokenJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// All tokens, secrets and weights here are invented. Now is Wednesday 2026-12-09T10:00:00Z, the zone UTC.
class WithingsWeightSourceTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private val oldest = LocalDate.of(2026, 12, 2)
    private val newest = LocalDate.of(2026, 12, 9)
    private val fake = WithingsFake()
    private val links = ExposedWithingsLinkRepository(DatabaseFactory.connect(tempDbPath()))
    private val garmin = FakeWeightSource()
    private val tokens1 =
        WithingsTokens("invented-access-1", "invented-refresh-1", Instant.parse("2026-12-09T12:00:00Z"))

    private fun connect(tokens: WithingsTokens = tokens1) = runBlocking { links.save(tokens) }

    private fun link() = runBlocking { links.get() }

    private fun fetch(
        zone: ZoneId = TEST_ZONE,
        from: LocalDate = oldest,
    ): WeightFetchResult {
        val client = WithingsClient(httpClient(fake.engine, decodesJson = false), WITHINGS_SETTINGS, fixedClock(now))
        return runBlocking { WithingsWeightSource(client, links, garmin, fixedClock(now), zone).fetch(from, newest) }
    }

    private fun resource(name: String): String = requireNotNull(javaClass.getResource("/withings/$name")).readText()

    private fun weighIns(result: WeightFetchResult): Map<LocalDate, Double> =
        (result as WeightFetchResult.Ok).weighIns.associate { it.date to it.weight.value }

    @Test
    fun `R4 - getmeas form and bearer token`() {
        connect()
        fetch()
        val call = fake.calls.single()
        assertEquals("https://wbsapi.withings.net/measure", call.url)
        assertEquals("Bearer invented-access-1", call.authorization)
        assertEquals(
            mapOf(
                "action" to "getmeas",
                "meastype" to "1",
                "category" to "1",
                "startdate" to "1796169600",
                "enddate" to "1796860799",
            ),
            call.form,
        )
    }

    @Test
    fun `R4 - first weigh-in per local day in kg`() {
        connect()
        fake.measures = { Answer(resource("measure-getmeas.json")) }
        assertEquals(
            WeightFetchResult.Ok(
                listOf(WeighIn(LocalDate.of(2026, 12, 7), Kg(82.55)), WeighIn(LocalDate.of(2026, 12, 8), Kg(82.3))),
            ),
            fetch(),
        )
    }

    @Test
    fun `R4 - day uses the server zone`() {
        connect()
        fake.measures = { Answer(measuresJson(measureGroup(1796772600, 82_400))) }
        assertEquals(mapOf(LocalDate.of(2026, 12, 9) to 82.4), weighIns(fetch(ZoneId.of("Europe/Amsterdam"))))
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.4), weighIns(fetch()))
    }

    @Test
    fun `R4 - skips ambiguous, sign-up, non-weight and invalid measures`() {
        connect()
        val day = 1796709600L // 2026-12-08T06:00Z
        fake.measures = {
            Answer(
                measuresJson(
                    measureGroup(day - 4 * 86_400, 81_000, attrib = 1),
                    measureGroup(day - 4 * 86_400 + 60, 81_500, attrib = 4),
                    measureGroup(day - 3 * 86_400, 80_000, category = 2),
                    measureGroup(day - 2 * 86_400, 18_000, type = 6),
                    measureGroup(day - 86_400, 0),
                    measureGroup(day - 86_400 + 60, -5),
                    """{"attrib":0,"category":1,"measures":[{"value":82000,"type":1,"unit":-3}]}""",
                    """{"date":$day,"attrib":0,"category":1,"measures":[{"type":1,"unit":-3}]}""",
                    """{"date":${day + 60},"attrib":0,"category":1,"measures":[{"value":83000,"type":1}]}""",
                    measureGroup(day + 120, 83_100, attrib = 2),
                    measureGroup(day + 180, 83_200, attrib = 7, unit = -3),
                    measureGroup(oldest.atStartOfDay(TEST_ZONE).toEpochSecond() - 1, 84_000),
                    // 1 × 10² kg, with an unknown key.
                    """{"date":${day + 240},"attrib":0,"category":1,"measures":[{"value":1,"type":1,"unit":2}],""" +
                        """"x":1}""",
                ),
            )
        }
        // Ambiguous, sign-up, goal, fat-only, zero, negative, undated and incomplete groups give no weigh-in, and
        // nor does a day before `oldest`; the hand-entered 83.1 is the earliest valid one of 2026-12-08.
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 83.1), weighIns(fetch()))
    }

    @Test
    fun `R4 - follows pages and stops on runaway paging`() {
        connect()
        fake.measures = { form ->
            when (form["offset"]) {
                null -> Answer(measuresJson(measureGroup(1796709600, 82_300), more = "1", offset = 400))
                else -> Answer(measuresJson(measureGroup(1796709600 - 60, 82_100), measureGroup(1796623200, 82_900)))
            }
        }
        assertEquals(
            mapOf(LocalDate.of(2026, 12, 7) to 82.9, LocalDate.of(2026, 12, 8) to 82.1),
            weighIns(fetch()),
        )
        assertEquals(listOf(null, "400"), fake.measureCalls.map { it.form["offset"] })
        assertEquals(fake.measureCalls[0].form, fake.measureCalls[1].form - "offset")

        fake.calls.clear()
        fake.measures = { Answer(measuresJson(more = "true", offset = 400)) }
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.Unavailable), fetch(), "same offset again")
        assertEquals(2, fake.measureCalls.size)

        var offset = 0
        fake.measures = { Answer(measuresJson(more = "1", offset = ++offset)) }
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.Unavailable), fetch(), "more than 10 pages")

        fake.measures = { Answer(measuresJson(more = "1").replace(",\"offset\":0", "")) }
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.Unavailable), fetch(), "more without offset")

        for (stop in listOf("0", "false", "null")) {
            fake.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300), more = stop)) }
            assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), weighIns(fetch()), stop)
        }
    }

    @Test
    fun `R4 - 601 and 429 rate limited, other failures unavailable`() {
        connect()
        val limited = WeightFetchResult.Failed(WellnessFetchResult.RateLimited(now.plusSeconds(900)))
        val unavailable = WeightFetchResult.Failed(WellnessFetchResult.Unavailable)
        val cases =
            listOf(
                Answer(statusJson(601)) to limited,
                Answer("", HttpStatusCode.TooManyRequests) to limited,
                Answer(statusJson(503)) to unavailable,
                Answer(statusJson(2555)) to unavailable,
                Answer("{}") to unavailable,
                Answer("", HttpStatusCode.BadGateway) to unavailable,
                Answer("<html>proxy</html>") to unavailable,
                Answer("""{"status":0,"body":{"measuregrps":"not a list"}}""") to unavailable,
                Answer("""{"status":0}""") to unavailable,
            )
        for ((answer, expected) in cases) {
            fake.measures = { answer }
            assertEquals(expected, fetch(), answer.body)
        }
        fake.measures = { throw java.io.IOException("invented network failure") }
        assertEquals(unavailable, fetch())

        // A failure on a later page is the result of the whole fetch.
        fake.measures = { form ->
            if (form["offset"] == null) Answer(measuresJson(more = "1", offset = 10)) else Answer(statusJson(601))
        }
        assertEquals(limited, fetch())
        assertTrue(link() is WithingsLink.Connected)
    }

    @Test
    fun `R4 - logs counts only`() {
        connect()
        fake.measures = { Answer(resource("measure-getmeas.json")) }
        val logs =
            captureLogs {
                fetch()
                fake.measures = { Answer(statusJson(2555)) }
                fetch()
                fake.measures = { Answer("", HttpStatusCode.BadGateway) }
                fetch()
                fake.measures = { throw java.io.IOException("invented failure at https://wbsapi.withings.net") }
                fetch()
            }
        assertTrue("Withings returned 3 measure groups (2 days with a weigh-in)" in logs, logs)
        assertTrue("Withings measures failed: status=2555" in logs, logs)
        assertTrue("Withings measures failed: http=502" in logs, logs)
        assertTrue("Withings measures request failed: IOException" in logs, logs)
        for (secret in listOf("invented-access", "82.3", "82.55", "2026-12", "179", "https://", "invented failure")) {
            assertFalse(secret in logs, "$secret in $logs")
        }
    }

    @Test
    fun `R5 - refreshes before expiry and saves rotated tokens first`() {
        connect(tokens1.copy(accessExpiresAt = Instant.parse("2026-12-09T10:04:00Z")))
        fake.token = { Answer(tokenJson("invented-access-2", "invented-refresh-2")) }
        var linkAtMeasure: WithingsLink? = null
        fake.measures = {
            linkAtMeasure = links.get()
            Answer(measuresJson())
        }
        fetch()

        val refresh = fake.calls.first()
        assertEquals("https://wbsapi.withings.net/v2/oauth2", refresh.url)
        assertEquals(
            mapOf(
                "action" to "requesttoken",
                "grant_type" to "refresh_token",
                "client_id" to "invented-id",
                "client_secret" to "invented-secret",
                "refresh_token" to "invented-refresh-1",
            ),
            refresh.form,
        )
        val renewed =
            WithingsLink.Connected(
                WithingsTokens("invented-access-2", "invented-refresh-2", Instant.parse("2026-12-09T13:00:00Z")),
            )
        assertEquals(renewed, linkAtMeasure)
        assertEquals(renewed, link())
        assertEquals("Bearer invented-access-2", fake.measureCalls.single().authorization)

        fake.calls.clear()
        connect(tokens1.copy(accessExpiresAt = Instant.parse("2026-12-09T10:06:00Z")))
        fetch()
        assertEquals(listOf("https://wbsapi.withings.net/measure"), fake.calls.map { it.url })
    }

    @Test
    fun `R5 - rejected refresh disconnects and deletes tokens`() {
        for (status in listOf(100, 101, 102, 200, 401, 503)) {
            fake.calls.clear()
            connect(tokens1.copy(accessExpiresAt = now))
            fake.token = { Answer(statusJson(status)) }
            lateinit var result: WeightFetchResult
            val logs = captureLogs { result = fetch() }
            assertEquals(WeightFetchResult.Failed(WellnessFetchResult.KeyRejected), result, "$status")
            assertEquals(WithingsLink.Disconnected, link(), "$status")
            assertTrue(fake.measureCalls.isEmpty(), "$status")
            assertEquals("Withings tokens rejected; disconnected", logs.trim(), "$status")
        }
    }

    @Test
    fun `R5 - invalid token gets one refresh and one retry`() {
        connect()
        var measureAnswers =
            mutableListOf(Answer(statusJson(401)), Answer(measuresJson(measureGroup(1796709600, 82_300))))
        fake.measures = { measureAnswers.removeAt(0) }
        fake.token = { Answer(tokenJson("invented-access-2", "invented-refresh-2")) }
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), weighIns(fetch()))
        assertEquals(listOf("measure", "oauth2", "measure"), fake.calls.map { it.url.substringAfterLast('/') })
        assertEquals("Bearer invented-access-2", fake.measureCalls.last().authorization)

        // Rejected again after the refresh: disconnected.
        fake.calls.clear()
        connect()
        measureAnswers = mutableListOf(Answer(statusJson(100)), Answer(statusJson(401)))
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.KeyRejected), fetch())
        assertEquals(WithingsLink.Disconnected, link())
        assertEquals(2, fake.measureCalls.size)

        // The token was already refreshed during this fetch: no second refresh.
        fake.calls.clear()
        connect(tokens1.copy(accessExpiresAt = now))
        measureAnswers = mutableListOf(Answer(statusJson(401)))
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.KeyRejected), fetch())
        assertEquals(WithingsLink.Disconnected, link())
        assertEquals(listOf("oauth2", "measure"), fake.calls.map { it.url.substringAfterLast('/') })
    }

    @Test
    fun `R5 - transient refresh failure keeps the connection`() {
        val expiring = tokens1.copy(accessExpiresAt = now)
        val cases =
            listOf(
                Answer(statusJson(601)) to WellnessFetchResult.RateLimited(now.plusSeconds(900)),
                Answer("", HttpStatusCode.TooManyRequests) to WellnessFetchResult.RateLimited(now.plusSeconds(900)),
                Answer(statusJson(2555)) to WellnessFetchResult.Unavailable,
                Answer("", HttpStatusCode.InternalServerError) to WellnessFetchResult.Unavailable,
                Answer("""{"status":0,"body":{"access_token":"invented-access-2"}}""") to
                    WellnessFetchResult.Unavailable,
                Answer(tokenJson("invented-access-2", "invented-refresh-2", expiresIn = 0)) to
                    WellnessFetchResult.Unavailable,
                Answer("not json") to WellnessFetchResult.Unavailable,
            )
        for ((answer, expected) in cases) {
            fake.calls.clear()
            connect(expiring)
            fake.token = { answer }
            assertEquals(WeightFetchResult.Failed(expected), fetch(), answer.body)
            assertEquals(WithingsLink.Connected(expiring), link(), answer.body)
            assertTrue(fake.measureCalls.isEmpty())
        }
    }

    @Test
    fun `R5 - disconnected makes no call and never falls back to garmin`() {
        runBlocking { links.disconnect() }
        assertEquals(WeightFetchResult.Failed(WellnessFetchResult.KeyRejected), fetch())
        assertTrue(fake.calls.isEmpty())
        assertTrue(garmin.ranges.isEmpty())
    }

    @Test
    fun `R5 - logs no tokens or secret`() {
        val logs =
            captureLogs {
                connect(tokens1.copy(accessExpiresAt = now))
                fake.token = { Answer(tokenJson("invented-access-2", "invented-refresh-2")) }
                fetch()
                connect(tokens1.copy(accessExpiresAt = now))
                fake.token = { Answer(statusJson(2555)) }
                fetch()
                fake.token = { Answer(statusJson(401)) }
                fetch()
            }
        for (secret in listOf("invented-access", "invented-refresh", "invented-secret", "invented-id")) {
            assertFalse(secret in logs, "$secret in $logs")
        }
    }

    @Test
    fun `R6 - garmin until linked, withings after`() {
        garmin.result = WeightFetchResult.Ok(listOf(WeighIn(newest, Kg(90.0))))
        assertEquals(garmin.result, fetch())
        assertEquals(listOf(oldest to newest), garmin.ranges)
        assertTrue(fake.calls.isEmpty())

        connect()
        fake.measures = { Answer(measuresJson(measureGroup(1796709600, 82_300))) }
        assertEquals(mapOf(LocalDate.of(2026, 12, 8) to 82.3), weighIns(fetch(from = LocalDate.of(2026, 8, 11))))
        assertEquals(1, garmin.ranges.size)
        assertEquals("1786406400", fake.measureCalls.single().form["startdate"])
    }
}
