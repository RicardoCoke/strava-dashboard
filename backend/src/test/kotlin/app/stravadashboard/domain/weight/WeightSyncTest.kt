package app.stravadashboard.domain.weight

import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.testsupport.FakeWeightSource
import app.stravadashboard.testsupport.MutableClock
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.captureLogs
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.weighIn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All weights here are invented.
class WeightSyncTest {
    private val now = Instant.parse("2026-12-09T08:00:00Z")
    private val today = WEIGHT_TODAY
    private val repo = ExposedWeightRepository(DatabaseFactory.connect(tempDbPath()))
    private val source = FakeWeightSource()
    private val sync = WeightSync(source, repo, MutableClock(now), TEST_ZONE)

    private fun stored() =
        runBlocking { repo.findBetween(today.minusDays(200), today).associate { it.date to it.weight.value } }

    @Test
    fun `R2 - success replaces range, prunes and records success`() =
        runBlocking {
            repo.replaceRange(today.minusDays(130), today, listOf(weighIn(121, 90.0), weighIn(3, 85.0)), now)
            source.result = WeightFetchResult.Ok(listOf(weighIn(120, 84.0), weighIn(0, 82.0), weighIn(-1, 1.0)))

            assertNull(sync.refresh(today))

            assertEquals(listOf(today.minusDays(120) to today), source.ranges)
            assertEquals(mapOf(today.minusDays(120) to 84.0, today to 82.0), stored())
            assertEquals(now, repo.lastSuccessAt())
        }

    @Test
    fun `R2 - edited and deleted weigh-ins are replaced`() =
        runBlocking {
            repo.saveLastSuccessAt(Instant.parse("2026-12-08T07:00:00Z"))
            repo.replaceRange(
                today.minusDays(10),
                today,
                listOf(weighIn(4, 82.9), weighIn(3, 83.0), weighIn(8, 84.0)),
                now,
            )
            source.result = WeightFetchResult.Ok(listOf(weighIn(4, 82.7)))

            sync.refresh(today)

            assertEquals(listOf(today.minusDays(7) to today), source.ranges)
            assertEquals(mapOf(today.minusDays(8) to 84.0, today.minusDays(4) to 82.7), stored())
        }

    @Test
    fun `R2 - 429 returns retry time, other failures keep rows`() =
        runBlocking {
            repo.replaceRange(today, today, listOf(weighIn(0, 82.0)), now)
            val until = now.plusSeconds(120)
            source.result = WeightFetchResult.Failed(WellnessFetchResult.RateLimited(until))
            assertEquals(until, sync.refresh(today))
            for (failure in listOf(WellnessFetchResult.KeyRejected, WellnessFetchResult.Unavailable)) {
                source.result = WeightFetchResult.Failed(failure)
                assertNull(sync.refresh(today))
            }
            assertEquals(mapOf(today to 82.0), stored())
            assertNull(repo.lastSuccessAt())
        }

    @Test
    fun `R2 - logs only the status and count, never weights or dates`() {
        source.result = WeightFetchResult.Ok(listOf(weighIn(3, 83.45), weighIn(0, 82.15)))
        val logged =
            captureLogs {
                runBlocking {
                    sync.refresh(today)
                    source.result = WeightFetchResult.Failed(WellnessFetchResult.RateLimited(now.plusSeconds(60)))
                    sync.refresh(today)
                }
            }
        assertTrue("Weight refresh finished: status=OK, weighIns=2" in logged, logged)
        assertTrue("Weight refresh stopped: status=RATE_LIMITED" in logged, logged)
        listOf("83.45", "82.15", "2026-").forEach { assertFalse(it in logged, "log leaked '$it'") }
    }

    @Test
    fun `033 R6 - switch waits for a refresh in flight`() =
        runBlocking {
            val events = mutableListOf<String>()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val answers = ArrayDeque(listOf(listOf(weighIn(1, 90.0), weighIn(5, 91.0)), listOf(weighIn(0, 82.0))))
            val slow =
                object : WeightSource {
                    override suspend fun fetch(
                        oldest: LocalDate,
                        newest: LocalDate,
                    ): WeightFetchResult {
                        entered.complete(Unit)
                        release.await()
                        return WeightFetchResult.Ok(answers.removeFirst())
                    }
                }
            val recording =
                object : WeightRepository by repo {
                    override suspend fun clear() {
                        events += "clear"
                        repo.clear()
                    }

                    override suspend fun saveLastSuccessAt(at: Instant) {
                        events += "saved"
                        repo.saveLastSuccessAt(at)
                    }
                }
            val sync = WeightSync(slow, recording, MutableClock(now), TEST_ZONE)

            val refresh = launch { sync.refresh(today) }
            entered.await()
            val switch = launch { sync.switchSource(today) { events += "link" } }
            yield()
            assertEquals(emptyList(), events, "the switch waits for the lock")
            release.complete(Unit)
            refresh.join()
            switch.join()

            assertEquals(listOf("saved", "clear", "link", "saved"), events)
            assertEquals(mapOf(today to 82.0), stored())
        }
}
