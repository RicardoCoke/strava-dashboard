package app.stravadashboard.domain

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HeartRateStream
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SpeedStream
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.StreamPaceStatus
import app.stravadashboard.domain.ports.ActivityDetail
import app.stravadashboard.domain.ports.ActivitySummary
import app.stravadashboard.domain.ports.SourceResult
import app.stravadashboard.domain.ports.SyncState
import app.stravadashboard.domain.ports.SyncStatus
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRunRepository
import app.stravadashboard.persistence.ExposedSyncStateRepository
import app.stravadashboard.testsupport.FakeActivitySource
import app.stravadashboard.testsupport.MutableClock
import app.stravadashboard.testsupport.NOW
import app.stravadashboard.testsupport.NO_CUT_OVER
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.kmLap
import app.stravadashboard.testsupport.run
import app.stravadashboard.testsupport.summary
import app.stravadashboard.testsupport.tempDbPath
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncServiceTest {
    private val database = DatabaseFactory.connect(tempDbPath())
    private val runs = ExposedRunRepository(database)
    private val syncState = ExposedSyncStateRepository(database)
    private val source = FakeActivitySource()
    private val clock = MutableClock()
    private val service = SyncService(source, runs, syncState, clock, TEST_ZONE, NO_CUT_OVER)

    // History start for today 2026-10-29 is 2026-03-19 (6 months + 41 days back); the list starts the day before.
    private val backfillStart = Instant.parse("2026-03-18T00:00:00Z")
    private val firstKeptDay = Instant.parse("2026-03-19T00:00:00Z")

    private fun daysAgo(days: Long): Instant = NOW.minus(Duration.ofDays(days))

    private fun sync(): SyncInfo = runBlocking { service.syncIfDue() }

    @Test
    fun `006 R7 - long easy run gets the same calls as an easy run`() {
        source.activities =
            listOf(
                summary(1, daysAgo(9), name = "Easy run"),
                summary(2, daysAgo(8), name = "Sunday long run", distanceMeters = 25_000.0),
            )
        sync()
        // Feature 013 adds one drift-streams call for long runs only; every other call is the same.
        val callsPerRun =
            source.activityCalls
                .filterNot { it.startsWith("driftstream") }
                .groupBy({ it.substringAfter(':') }, { it.substringBefore(':') })
        assertEquals(callsPerRun.getValue("1").sorted(), callsPerRun.getValue("2").sorted())
        assertTrue("detail" in callsPerRun.getValue("2"))
        assertTrue(source.calls.none { it.startsWith("stream") })
    }

    private fun stream(): SpeedStream {
        val speeds = List(600) { 3.0 } + List(5) { List(360) { 4.0 } + List(120) { 2.5 } }.flatten()
        return SpeedStream(speeds.indices.map(::Seconds), speeds.map(::MetersPerSecond))
    }

    @Test
    fun `R2 - first sync imports from history start with pagination`() {
        source.activities = (1..250L).map { summary(it, firstKeptDay.plus(Duration.ofHours(it))) }

        sync()

        assertEquals(listOf("list:1", "list:2"), source.calls.filter { it.startsWith("list") })
        assertEquals(listOf(backfillStart, backfillStart), source.listAfters)
        assertEquals(250, runBlocking { runs.findAll() }.size)
        assertNotNull(runBlocking { syncState.get() }.listCursor)
    }

    @Test
    fun `R4 - interrupted import restarts from backfill start`() {
        source.activities = (1..250L).map { summary(it, firstKeptDay.plus(Duration.ofHours(it))) }
        source.failFromCall = 2
        source.failure = SourceResult.RateLimited(NOW.plus(Duration.ofMinutes(5)))

        assertEquals(SyncStatus.RATE_LIMITED, sync().status)
        assertNull(runBlocking { syncState.get() }.listCursor)

        source.failFromCall = null
        source.listAfters.clear()
        clock.advance(Duration.ofMinutes(10))
        sync()

        assertEquals(backfillStart, source.listAfters.first())
        assertEquals(250, runBlocking { runs.findAll() }.size)
    }

    @Test
    fun `R4 - incremental sync lists after newest stored run or seven days ago`() {
        source.activities = listOf(summary(1, Instant.parse("2026-10-27T06:00:00Z")))
        sync()
        clock.advance(Duration.ofMinutes(20))
        source.listAfters.clear()
        sync()
        assertEquals(Instant.parse("2026-10-22T10:20:00Z"), source.listAfters.single())
    }

    @Test
    fun `R4 - after a long break the list starts at the newest stored run`() {
        val newest = Instant.parse("2026-10-01T06:00:00Z")
        source.activities = listOf(summary(1, newest))
        sync()
        clock.advance(Duration.ofMinutes(20))
        source.listAfters.clear()
        sync()
        assertEquals(newest, source.listAfters.single())
    }

    @Test
    fun `R4 - fresh DB within 15 minutes makes no Strava calls`() {
        source.activities = listOf(summary(1, daysAgo(2)))
        sync()
        source.calls.clear()
        clock.advance(Duration.ofMinutes(14))

        val info = sync()

        assertTrue(source.calls.isEmpty())
        assertEquals(SyncStatus.OK, info.status)
    }

    @Test
    fun `R4 - details fetched newest first`() {
        source.activities = listOf(summary(1, daysAgo(3)), summary(2, daysAgo(1)), summary(3, daysAgo(2)))
        source.details[2] = ActivityDetail("A description", listOf(kmLap(0, 300)))

        sync()

        assertEquals(
            listOf("detail:2", "detail:3", "detail:1"),
            source.activityCalls.filter { it.startsWith("detail") },
        )
        val stored = runBlocking { runs.findAll() }.single { it.id.value == 2L }
        assertEquals("A description", stored.description)
        assertEquals(listOf(kmLap(0, 300)), stored.laps)
    }

    @Test
    fun `R4 - outdoor workout gets one streams call and only derived pace is stored`() {
        source.activities = listOf(summary(1, daysAgo(10), name = "5x6min"))
        source.streams[1] = stream()

        sync()

        assertEquals(listOf("detail:1", "stream:1", "hrstream:1"), source.activityCalls)
        val stored = runBlocking { runs.findAll() }.single().streamPace
        assertEquals("5x6min", stored?.typeKey)
        assertEquals(StreamPaceStatus.COMPUTED, stored?.status)
        assertEquals(250, stored?.pace?.value)
    }

    @Test
    fun `R4 - missing streams stored as unavailable and not retried`() {
        source.activities = listOf(summary(1, daysAgo(10), name = "5x6min"))
        sync()
        assertEquals(StreamPaceStatus.UNAVAILABLE, runBlocking { runs.findAll() }.single().streamPace?.status)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(source.activityCalls.none { it.startsWith("stream") })
    }

    @Test
    fun `R4 - no streams calls for treadmill or easy runs`() {
        source.activities =
            listOf(summary(1, daysAgo(10), name = "5x6min", trainer = true), summary(2, daysAgo(9), name = "Easy run"))
        sync()
        assertTrue(source.calls.none { it.startsWith("stream") })
    }

    @Test
    fun `R4 - detail and stream calls share the 80 call budget with list pages in priority order`() {
        // 60 workouts: 1 list page and 60 detail calls first, then only 19 of the 60 stream calls fit the budget.
        source.activities =
            (1..60L).map { summary(it, daysAgo(30).plus(Duration.ofHours(it)), name = "5x6min", heartRate = null) }

        val info = sync()

        assertEquals(80, source.calls.size)
        assertTrue(source.activityCalls.take(60).all { it.startsWith("detail") })
        assertEquals(listOf("stream:60", "stream:59"), source.activityCalls.drop(60).take(2))
        assertEquals(SyncStatus.PARTIAL, info.status)
        assertEquals(41, info.runsPendingDetail)
    }

    @Test
    fun `R4 - recent runs get detail refetched after one hour`() {
        source.activities = listOf(summary(1, daysAgo(2)), summary(2, daysAgo(10)))
        sync()
        source.details[1] = ActivityDetail("4:10 4:05", emptyList())
        source.calls.clear()
        clock.advance(Duration.ofMinutes(61))

        sync()

        assertEquals(listOf("detail:1"), source.activityCalls)
        assertEquals("4:10 4:05", runBlocking { runs.findAll() }.single { it.id.value == 1L }.description)
    }

    @Test
    fun `R4 - type key change triggers new streams call`() {
        source.activities = listOf(summary(1, daysAgo(2), name = "5x6min"))
        sync()
        source.activities = listOf(summary(1, daysAgo(2), name = "4x8min"))
        source.calls.clear()
        clock.advance(Duration.ofMinutes(61))

        sync()

        assertTrue("stream:1" in source.activityCalls)
        assertEquals("4x8min", runBlocking { runs.findAll() }.single().streamPace?.typeKey)
    }

    @Test
    fun `R4 - non runs are not stored and retyped runs are deleted`() {
        source.activities = listOf(summary(1, daysAgo(2)), summary(2, daysAgo(2), sportType = "Ride"))
        sync()
        assertEquals(listOf(1L), runBlocking { runs.findAll() }.map { it.id.value })

        source.activities = listOf(summary(1, daysAgo(2), sportType = "Walk"))
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(runBlocking { runs.findAll() }.isEmpty())
    }

    @Test
    fun `R4 - remaining calls report partial status`() {
        source.activities = (1..100L).map { summary(it, daysAgo(20).plus(Duration.ofHours(it)), heartRate = null) }

        val first = sync()
        assertEquals(SyncStatus.PARTIAL, first.status)
        assertEquals(21, first.runsPendingDetail)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(15))
        val second = sync()
        assertEquals(21, source.activityCalls.size)
        assertEquals(SyncStatus.OK, second.status)
    }

    @Test
    fun `R5 - 429 stops sync and sets retryAfter`() {
        val until = Instant.parse("2026-10-29T10:15:00Z")
        source.activities = (1..5L).map { summary(it, daysAgo(it)) }
        source.failFromCall = 3
        source.failure = SourceResult.RateLimited(until)

        val info = sync()

        assertEquals(SyncStatus.RATE_LIMITED, info.status)
        assertEquals(until, info.retryAfter)
        assertEquals(3, source.calls.size)
        assertEquals(1, runBlocking { runs.findAll() }.count { it.detailFetchedAt != null })
    }

    @Test
    fun `R5 - no Strava calls before retryAfter`() {
        val until = NOW.plus(Duration.ofMinutes(15))
        source.activities = listOf(summary(1, daysAgo(1)))
        source.failFromCall = 1
        source.failure = SourceResult.RateLimited(until)
        sync()
        source.calls.clear()
        source.failFromCall = null
        clock.advance(Duration.ofMinutes(5))

        val info = sync()

        assertTrue(source.calls.isEmpty())
        assertEquals(SyncStatus.RATE_LIMITED, info.status)
        assertEquals(until, info.retryAfter)
    }

    @Test
    fun `R5 - network failure serves DB with stravaUnavailable`() {
        source.activities = listOf(summary(1, daysAgo(1)))
        sync()
        val lastSynced = runBlocking { syncState.get() }.lastSuccessfulSyncAt
        clock.advance(Duration.ofMinutes(20))
        source.failFromCall = 1
        source.failure = SourceResult.Unavailable

        val info = sync()

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, info.status)
        assertEquals(lastSynced, info.lastSyncedAt)
        assertEquals(1, runBlocking { runs.findAll() }.size)
    }

    private fun hrStream(): HeartRateStream =
        HeartRateStream(listOf(0, 1, 2, 3).map(::Seconds), listOf(140, 140, 160, 180).map(::Bpm))

    /** Stores runs as a pre-008 store would have them: detail fetched, but no moving time or lap HR. */
    private fun storeOldDetails(vararg summaries: ActivitySummary) {
        runBlocking {
            runs.upsertSummaries(summaries.toList())
            summaries.forEach { runs.saveDetail(it.id, ActivityDetail(null, emptyList()), daysAgo(1)) }
        }
        transaction(database) { exec("UPDATE runs SET moving_time_s = NULL") }
    }

    @Test
    fun `008 R2 - old details with HR are refetched once after missing details`() {
        val old = summary(1, daysAgo(10))
        val oldNoHr = summary(2, daysAgo(9), heartRate = null)
        val fresh = summary(3, daysAgo(2))
        storeOldDetails(old, oldNoHr)
        source.activities = listOf(old, oldNoHr, fresh)
        source.details[1] = ActivityDetail(null, listOf(kmLap(1, 300, heartRate = 160.0)), Seconds(3000))

        sync()

        assertEquals(listOf("detail:3", "detail:1"), source.activityCalls.filter { it.startsWith("detail") })
        val stored = runBlocking { runs.findAll() }.associateBy { it.id.value }
        assertEquals(Seconds(3000), stored.getValue(1).movingTime)
        assertEquals(listOf(160.0), stored.getValue(1).laps?.map { it.averageHeartRateBpm })
        assertNull(stored.getValue(2).movingTime)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(source.activityCalls.none { it == "detail:1" || it == "detail:2" })
    }

    @Test
    fun `008 R2 - refetch counts as pending and 429 stops the sync`() {
        storeOldDetails(summary(1, daysAgo(10)))
        source.activities = listOf(summary(1, daysAgo(10)))
        source.failFromCall = 2
        source.failure = SourceResult.RateLimited(NOW.plus(Duration.ofMinutes(15)))

        val info = sync()

        assertEquals(listOf("list:1", "detail:1"), source.calls)
        assertEquals(SyncStatus.RATE_LIMITED, info.status)
        assertEquals(1, info.runsPendingDetail)
    }

    /** Stores runs as a pre-016 store would have them: detail (with moving time) fetched, but no splits saved. */
    private fun storePre016Details(vararg summaries: ActivitySummary) {
        runBlocking {
            runs.upsertSummaries(summaries.toList())
            summaries.forEach { runs.saveDetail(it.id, ActivityDetail(null, emptyList(), Seconds(3000)), daysAgo(1)) }
        }
        transaction(database) { exec("UPDATE runs SET splits_saved = NULL") }
    }

    @Test
    fun `016 R1 - old outdoor details with HR are refetched once for splits`() {
        val old = summary(1, daysAgo(10))
        val fresh = summary(2, daysAgo(2))
        storePre016Details(old)
        source.activities = listOf(old, fresh)
        val splits = listOf(Split(1, Meters(1000.0), Seconds(300), Meters(5.0), 150.0, MetersPerSecond(3.4)))
        source.details[1] = ActivityDetail(null, emptyList(), Seconds(3000), splits)

        sync()

        assertEquals(listOf("detail:2", "detail:1"), source.activityCalls.filter { it.startsWith("detail") })
        assertEquals(splits, runBlocking { runs.findAll() }.single { it.id.value == 1L }.splits)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(source.activityCalls.none { it == "detail:1" })
    }

    @Test
    fun `016 R1 - no splits refetch for treadmill or no HR`() {
        val treadmill = summary(1, daysAgo(10), trainer = true)
        val noHr = summary(2, daysAgo(9), heartRate = null)
        storePre016Details(treadmill, noHr)
        source.activities = listOf(treadmill, noHr)

        sync()

        assertTrue(source.activityCalls.none { it.startsWith("detail") })
    }

    @Test
    fun `016 R1 - splits refetch counts as pending and 429 stops sync writing nothing`() {
        storePre016Details(summary(1, daysAgo(10)))
        source.activities = listOf(summary(1, daysAgo(10)))
        source.failFromCall = 2
        source.failure = SourceResult.RateLimited(NOW.plus(Duration.ofMinutes(15)))

        val info = sync()

        assertEquals(listOf("list:1", "detail:1"), source.calls)
        assertEquals(SyncStatus.RATE_LIMITED, info.status)
        assertEquals(1, info.runsPendingDetail)
        assertNull(runBlocking { runs.findAll() }.single().splits)
    }

    @Test
    fun `016 R1 - lap heart rate refetch comes before splits refetch`() {
        // Run 1 (older) waits for lap heart rate; run 2 (newer) only for splits. Both helpers update every row,
        // so run 1 is stored first: it then needs both refetches, run 2 only splits.
        storeOldDetails(summary(1, daysAgo(10)))
        storePre016Details(summary(2, daysAgo(3)))
        source.activities = listOf(summary(1, daysAgo(10)), summary(2, daysAgo(3)))

        sync()

        assertEquals(listOf("detail:1", "detail:2"), source.activityCalls.filter { it.startsWith("detail") })
    }

    @Test
    fun `016 R1 - 404 on splits refetch deletes the run`() {
        storePre016Details(summary(1, daysAgo(10)))
        source.activities = listOf(summary(1, daysAgo(10)))
        source.failFromCall = 2
        source.failure = SourceResult.NotFound

        sync()

        assertEquals(emptyList(), runBlocking { runs.findAll() })
    }

    @Test
    fun `016 R1 - unavailable source on splits refetch writes nothing`() {
        storePre016Details(summary(1, daysAgo(10)))
        source.activities = listOf(summary(1, daysAgo(10)))
        source.failFromCall = 2
        source.failure = SourceResult.Unavailable

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, sync().status)
        assertNull(runBlocking { runs.findAll() }.single().splits)
    }

    @Test
    fun `016 R1 - unavailable on splits refetch leaves the run pending`() {
        storePre016Details(summary(1, daysAgo(10)))
        source.activities = listOf(summary(1, daysAgo(10)))
        source.failFromCall = 2

        val info = sync()

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, info.status)
        assertEquals(1, info.runsPendingDetail)
        assertNull(runBlocking { runs.findAll() }.single().splits)
    }

    @Test
    fun `016 R1 - each run is planned once across detail groups`() {
        storeOldDetails(summary(1, daysAgo(10)))
        transaction(database) { exec("UPDATE runs SET splits_saved = NULL") }
        source.activities = listOf(summary(1, daysAgo(10)))

        sync()

        assertEquals(listOf("detail:1"), source.activityCalls.filter { it.startsWith("detail") })
    }

    @Test
    fun `R2 - prune keeps the warm-up history`() {
        source.activities =
            listOf(
                summary(1, Instant.parse("2026-03-18T07:00:00Z")),
                summary(2, Instant.parse("2026-03-19T07:00:00Z")),
            )
        sync()
        assertEquals(listOf(2L), runBlocking { runs.findAll() }.map { it.id.value })
    }

    @Test
    fun `R2 - pre-005 database re-lists from history start once`() {
        source.activities = listOf(summary(1, daysAgo(2)), summary(2, Instant.parse("2026-04-01T07:00:00Z")))
        val cursor = daysAgo(2)
        runBlocking { syncState.save(SyncState(listCursor = cursor, lastSuccessfulSyncAt = NOW)) }
        clock.advance(Duration.ofMinutes(20))

        sync()

        assertEquals(listOf(backfillStart), source.listAfters)
        assertEquals(backfillStart, runBlocking { syncState.get() }.historyStart)
        assertEquals(setOf(1L, 2L), runBlocking { runs.findAll() }.map { it.id.value }.toSet())

        source.listAfters.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertEquals(listOf(Instant.parse("2026-10-22T10:40:00Z")), source.listAfters)
    }

    @Test
    fun `R3 - streams heart rate once for runs with HR and stores only the histogram`() {
        source.activities = listOf(summary(1, daysAgo(2)), summary(2, daysAgo(1), heartRate = null))
        source.hrStreams[1] = hrStream()

        sync()

        assertEquals(listOf("hrstream:1"), source.activityCalls.filter { it.startsWith("hrstream") })
        val stored = runBlocking { runs.findAll() }.associateBy { it.id.value }
        assertEquals(HrHistogramStatus.COMPUTED, stored.getValue(1).hrHistogram?.status)
        assertEquals(
            mapOf(140 to 2, 160 to 1),
            stored
                .getValue(1)
                .hrHistogram
                ?.histogram
                ?.secondsByBpm,
        )
        assertNull(stored.getValue(2).hrHistogram)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(source.calls.none { it.startsWith("hrstream") })
    }

    @Test
    fun `R3 - 404 or missing heartrate stores UNAVAILABLE and is not retried`() {
        source.activities = listOf(summary(1, daysAgo(2)))
        sync()
        val stored = runBlocking { runs.findAll() }.single().hrHistogram
        assertEquals(HrHistogramResult(HrHistogramStatus.UNAVAILABLE, null), stored)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(20))
        sync()
        assertTrue(source.calls.none { it.startsWith("hrstream") })
    }

    @Test
    fun `R3 - HR streams share the call cap newest first and count as pending`() {
        source.activities = (1..50L).map { summary(it, daysAgo(20).plus(Duration.ofHours(it))) }

        val first = sync()

        assertEquals(80, source.calls.size)
        assertTrue(source.activityCalls.take(50).all { it.startsWith("detail") })
        assertEquals(listOf("hrstream:50", "hrstream:49"), source.activityCalls.drop(50).take(2))
        assertEquals(SyncStatus.PARTIAL, first.status)
        assertEquals(21, first.runsPendingDetail)

        source.calls.clear()
        clock.advance(Duration.ofMinutes(15))
        val second = sync()
        assertEquals(21, source.activityCalls.count { it.startsWith("hrstream") })
        assertEquals(SyncStatus.OK, second.status)
    }

    @Test
    fun `R3 - 429 on HR stream stops sync and leaves the run pending`() {
        val until = NOW.plus(Duration.ofMinutes(15))
        source.activities = listOf(summary(1, daysAgo(2)))
        source.failFromCall = 3
        source.failure = SourceResult.RateLimited(until)

        val info = sync()

        assertEquals(listOf("list:1", "detail:1", "hrstream:1"), source.calls)
        assertEquals(SyncStatus.RATE_LIMITED, info.status)
        assertNull(runBlocking { runs.findAll() }.single().hrHistogram)
        assertEquals(1, info.runsPendingDetail)
    }

    @Test
    fun `R3 - network failure on HR stream leaves the run pending`() {
        source.activities = listOf(summary(1, daysAgo(2)))
        source.failFromCall = 3
        source.failure = SourceResult.Unavailable

        assertEquals(SyncStatus.PARTIAL, sync().status)
        assertNull(runBlocking { runs.findAll() }.single().hrHistogram)
    }

    @Test
    fun `one run the source can't deliver doesn't hold up the others`() {
        source.activities = (1..3L).map { summary(it, daysAgo(it + 10)) }
        source.failingCalls = setOf("detail:2", "hrstream:2")

        assertEquals(SyncStatus.PARTIAL, sync().status)

        val withHeartRate = runBlocking { runs.findAll() }.filter { it.hrHistogram != null }.map { it.id.value }
        assertEquals(setOf(1L, 3L), withHeartRate.toSet())
        // Only that run is left: the next sync tries it once and then waits, instead of using up the call budget.
        source.calls.clear()
        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, sync().status)
        sync()
        assertEquals(listOf("list:1", "detail:2"), source.calls)
    }

    @Test
    fun `a second failing run ends the sync`() {
        source.activities = (1..5L).map { summary(it, daysAgo(it)) }
        source.failFromCall = 2

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, sync().status)

        assertEquals(listOf("list:1", "detail:1", "detail:2"), source.calls)
    }

    @Test
    fun `R4 - two syncs in one window share the 80 call budget`() {
        // A first import of 30 runs at 10:02 uses 31 calls; 49 are left for the rest of the window.
        clock.advance(Duration.ofMinutes(2))
        source.activities = (1..30L).map { summary(it, daysAgo(20).plus(Duration.ofHours(it)), heartRate = null) }
        sync()
        assertEquals(31, source.calls.size)

        source.activities += (31..100L).map { summary(it, daysAgo(3).plus(Duration.ofMinutes(it)), heartRate = null) }
        source.calls.clear()
        clock.advance(Duration.ofMinutes(10))
        // Make the 10:12 sync due, as a backlog or a stale list would.
        runBlocking { syncState.save(syncState.get().copy(lastSuccessfulSyncAt = NOW.minus(Duration.ofMinutes(15)))) }
        val second = sync()

        assertEquals(49, source.calls.size)
        assertEquals(SyncStatus.PARTIAL, second.status)
    }

    @Test
    fun `R4 - budget running out during list pass keeps cursor`() {
        val tiny =
            SyncService(source, runs, syncState, clock, TEST_ZONE, NO_CUT_OVER, CallBudget(clock, callsPerWindow = 1))
        source.activities = (1..250L).map { summary(it, firstKeptDay.plus(Duration.ofHours(it))) }

        val info = runBlocking { tiny.syncIfDue() }

        assertEquals(listOf("list:1"), source.calls)
        assertEquals(SyncStatus.PARTIAL, info.status)
        assertNull(runBlocking { syncState.get() }.listCursor)
        assertEquals(NOW, runBlocking { syncState.get() }.lastAttemptAt)
    }

    @Test
    fun `R5 - unreachable strava records unavailable and attempt time`() {
        source.activities = listOf(summary(1, daysAgo(1)))
        source.failFromCall = 1

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, sync().status)

        val state = runBlocking { syncState.get() }
        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, state.lastStatus)
        assertEquals(NOW, state.lastAttemptAt)
    }

    @Test
    fun `R5 - unexpected exception is caught and logged by class name only`() {
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        root.addAppender(appender)
        source.activities = listOf(summary(1, daysAgo(1)))
        source.exception = IllegalStateException("Invented secret detail")

        val info =
            try {
                sync()
            } finally {
                root.detachAppender(appender)
            }

        assertEquals(SyncStatus.SOURCE_UNAVAILABLE, info.status)
        assertEquals(NOW, runBlocking { syncState.get() }.lastAttemptAt)
        val logged = appender.list.joinToString("\n") { it.formattedMessage + (it.throwableProxy?.message ?: "") }
        assertTrue("IllegalStateException" in logged)
        assertFalse("Invented secret detail" in logged)
    }

    // Feature 021: NOW is Thu 2026-10-29, so a cut-over on Mon 2026-10-26 keeps three days of "Garmin" runs.
    private val cutOver = LocalDate.of(2026, 10, 26)
    private val cutOverService = SyncService(source, runs, syncState, clock, TEST_ZONE, cutOver)

    @Test
    fun `021 R3 - activities before the cut-over are not stored`() {
        // A Strava run already stored on 10-20; Garmin lists the same run (a new ID) and one after the cut-over.
        runBlocking { runs.upsertSummaries(listOf(summary(1, daysAgo(9)))) }
        source.activities = listOf(summary(2, daysAgo(9)), summary(3, daysAgo(1)))

        runBlocking { cutOverService.syncIfDue() }

        assertEquals(listOf(1L, 3L), runBlocking { runs.findAll() }.map { it.id.value }.sorted())
    }

    @Test
    fun `021 - a Strava copy stored on or after the cut-over is replaced by the Garmin run`() {
        // Synced from Strava on the cut-over day before the switch; Garmin lists the same run under its own ID.
        runBlocking { runs.upsertSummaries(listOf(summary(1, daysAgo(1)))) }
        source.activities = listOf(summary(2, daysAgo(1)))

        runBlocking { cutOverService.syncIfDue() }

        assertEquals(listOf(2L), runBlocking { runs.findAll() }.map { it.id.value })
        assertFalse(source.calls.any { it.endsWith(":1") && !it.startsWith("list") })
    }

    @Test
    fun `021 R6 - runs before the cut-over get no source calls and stay unchanged`() {
        // Pending in every way and inside the 7-day recheck window, but from before the cut-over.
        runBlocking { runs.upsertSummaries(listOf(summary(1, daysAgo(4), heartRate = 150.0))) }
        val before = runBlocking { runs.findAll() }

        val info = runBlocking { cutOverService.syncIfDue() }

        assertEquals(listOf("list:1"), source.calls)
        assertEquals(before, runBlocking { runs.findAll() })
        assertEquals(0, info.runsPendingDetail)
        assertEquals(SyncStatus.OK, info.status)
    }

    @Test
    fun `021 R6 - pending count ignores runs before the cut-over`() {
        val old = run(id = 1, date = LocalDate.of(2026, 10, 25), laps = null)
        val new = run(id = 2, date = LocalDate.of(2026, 10, 28), laps = null)
        assertEquals(1, SyncPolicy.pendingCount(listOf(old, new), cutOver))
        assertEquals(
            listOf(2L),
            SyncPolicy.plan(SyncPhase.MISSING_DETAILS, listOf(old, new), NOW, cutOver).map {
                it.run.id.value
            },
        )
    }

    @Test
    fun `021 R6 - a fresh store imports from the cut-over once, then lists incrementally`() {
        // A cut-over 20 days back, so the 7-day window can take over once the import is recorded.
        val earlier = SyncService(source, runs, syncState, clock, TEST_ZONE, LocalDate.of(2026, 10, 9))
        source.activities = listOf(summary(1, daysAgo(2)))
        runBlocking { earlier.syncIfDue() }
        assertEquals(listOf(Instant.parse("2026-10-09T00:00:00Z")), source.listAfters)
        assertEquals(backfillStart, runBlocking { syncState.get() }.historyStart)
        clock.advance(Duration.ofMinutes(20))
        source.listAfters.clear()

        runBlocking { earlier.syncIfDue() }

        assertEquals(listOf(NOW.plus(Duration.ofMinutes(20)).minus(Duration.ofDays(7))), source.listAfters)
    }

    @Test
    fun `021 R6 - listAfter is never before the cut-over`() {
        val start = cutOver.atStartOfDay(TEST_ZONE).toInstant()
        assertEquals(start, SyncPolicy.listAfter(SyncState(), NOW, TEST_ZONE, cutOver))
        val imported = SyncState(listCursor = daysAgo(20), historyStart = backfillStart)
        assertEquals(start, SyncPolicy.listAfter(imported, NOW, TEST_ZONE, cutOver))
        assertEquals(daysAgo(20), SyncPolicy.listAfter(imported, NOW, TEST_ZONE, NO_CUT_OVER))
    }
}
