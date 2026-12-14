package app.stravadashboard.domain.wellness

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.rings.RingsSync
import app.stravadashboard.domain.rings.RingsSyncTest.FakeRingDaySource
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.weight.WeightSync
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRingDayRepository
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.persistence.ExposedWellnessRepository
import app.stravadashboard.testsupport.FakeWeightSource
import app.stravadashboard.testsupport.FakeWellnessSource
import app.stravadashboard.testsupport.MutableClock
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WELLNESS_TODAY
import app.stravadashboard.testsupport.captureLogs
import app.stravadashboard.testsupport.tempDbPath
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All data here is invented. The weight step (feature 032) inside the 015 wellness refresh.
class WellnessSyncWeightTest {
    private val now = Instant.parse("2026-10-31T10:00:00Z")
    private val clock = MutableClock(now)
    private val database = DatabaseFactory.connect(tempDbPath())
    private val repo = ExposedWellnessRepository(database)
    private val weightRepo = ExposedWeightRepository(database)
    private val source = FakeWellnessSource()
    private val weightSource = FakeWeightSource()

    private fun sync(
        ringSource: FakeRingDaySource = FakeRingDaySource(),
        weights: WeightRepository = weightRepo,
    ) = WellnessSync(
        source,
        repo,
        clock,
        TEST_ZONE,
        RingsSync(ringSource, ExposedRingDayRepository(database), Bpm(170), clock, TEST_ZONE),
        WeightSync(weightSource, weights, clock, TEST_ZONE),
    )

    private fun state(): WellnessState = runBlocking { repo.getState() }

    @Test
    fun `R2 - weight runs after rings only on wellness success`() =
        runBlocking {
            val ringSource = FakeRingDaySource()
            var ringCallsBeforeWeight = -1
            weightSource.onFetch = { ringCallsBeforeWeight = ringSource.calls.size }
            sync(ringSource).refreshIfDue()
            assertEquals(1, weightSource.ranges.size)
            assertTrue(ringCallsBeforeWeight > 0)

            sync().refreshIfDue() // not due yet
            val failures =
                listOf(
                    WellnessFetchResult.Unavailable,
                    WellnessFetchResult.KeyRejected,
                    WellnessFetchResult.RateLimited(now),
                )
            failures.forEachIndexed { i, failure ->
                clock.now = now.plusSeconds(3_600L * (i + 1))
                source.result = failure
                sync().refreshIfDue()
            }
            // The wellness fetch ran for each failure, the weight fetch for none of them.
            assertEquals(1 + failures.size, source.ranges.size)
            assertEquals(1, weightSource.ranges.size)
        }

    @Test
    fun `R2 - rings 429 skips weight`() =
        runBlocking {
            val until = now.plusSeconds(120)
            val first = WELLNESS_TODAY.minusDays(92)
            sync(FakeRingDaySource(mapOf(first to WellnessFetchResult.RateLimited(until)))).refreshIfDue()
            assertTrue(weightSource.ranges.isEmpty())
            assertEquals(until, state().retryAfter)
        }

    @Test
    fun `R2 - weight 429 sets wellness retryAfter and keeps OK`() =
        runBlocking {
            val until = now.plusSeconds(300)
            weightSource.result = WeightFetchResult.Failed(WellnessFetchResult.RateLimited(until))
            sync().refreshIfDue()
            assertEquals(WellnessFetchStatus.OK, state().lastStatus)
            assertEquals(until, state().retryAfter)

            clock.now = now.plusSeconds(3_600)
            weightSource.result = WeightFetchResult.Failed(WellnessFetchResult.KeyRejected)
            sync().refreshIfDue()
            assertEquals(WellnessFetchStatus.OK, state().lastStatus)
            assertNull(state().retryAfter)
        }

    @Test
    fun `R2 - unexpected weight error is contained`() =
        runBlocking {
            val broken =
                object : WeightRepository by weightRepo {
                    override suspend fun replaceRange(
                        from: LocalDate,
                        to: LocalDate,
                        weighIns: List<WeighIn>,
                        fetchedAt: Instant,
                    ): Unit = error("disk full")
                }
            val logged = captureLogs { runBlocking { sync(weights = broken).refreshIfDue() } }
            assertEquals(WellnessFetchStatus.OK, state().lastStatus)
            assertNull(state().retryAfter)
            assertTrue("Weight refresh failed unexpectedly: IllegalStateException" in logged, logged)
            assertFalse("disk full" in logged, logged)
        }
}
