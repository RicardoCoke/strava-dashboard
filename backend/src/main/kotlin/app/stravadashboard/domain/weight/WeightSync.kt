package app.stravadashboard.domain.weight

import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.domain.wellness.WellnessFetchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Refreshes the weigh-in cache from the person's weight source (feature 032, R2), as a step of the wellness refresh.
 * A failure keeps the cached rows; only statuses and counts are logged, never weights or dates. One lock covers
 * [refresh] and [switchSource], so a refresh in flight can't write the old source's weigh-ins after a switch (033).
 */
class WeightSync(
    private val source: WeightSource,
    private val repo: WeightRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    private val lock = Mutex()

    /** Returns when to retry after a 429, otherwise null. */
    suspend fun refresh(today: LocalDate): Instant? = lock.withLock { refreshUnlocked(today) }

    /**
     * Connecting Withings (033 R3): clears the cache, runs [link] (which makes Withings the source), then refills
     * 120 days. A failing [clear][WeightRepository.clear] or [link] propagates; a failing refill only leaves the
     * back-fill to the next refresh.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun switchSource(
        today: LocalDate,
        link: suspend () -> Unit,
    ) {
        lock.withLock {
            repo.clear()
            link()
            try {
                refreshUnlocked(today)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Weight refill failed unexpectedly: {}", e::class.simpleName)
            }
        }
    }

    private suspend fun refreshUnlocked(today: LocalDate): Instant? {
        val now = clock.instant()
        val range = WeightPolicy.fetchRange(repo.lastSuccessAt(), today, zone)
        return when (val result = source.fetch(range.start, range.endInclusive)) {
            is WeightFetchResult.Ok -> {
                val weighIns = result.weighIns.filter { it.date in range }
                repo.replaceRange(range.start, range.endInclusive, weighIns, now)
                repo.pruneBefore(WeightPolicy.pruneCutoff(today))
                repo.saveLastSuccessAt(now)
                log.info("Weight refresh finished: status={}, weighIns={}", WellnessFetchStatus.OK, weighIns.size)
                null
            }
            is WeightFetchResult.Failed -> {
                log.info("Weight refresh stopped: status={}", statusOf(result.result))
                (result.result as? WellnessFetchResult.RateLimited)?.until
            }
        }
    }

    private fun statusOf(result: WellnessFetchResult): WellnessFetchStatus =
        when (result) {
            is WellnessFetchResult.RateLimited -> WellnessFetchStatus.RATE_LIMITED
            WellnessFetchResult.KeyRejected -> WellnessFetchStatus.KEY_REJECTED
            else -> WellnessFetchStatus.UNAVAILABLE
        }

    private companion object {
        val log = LoggerFactory.getLogger(WeightSync::class.java)
    }
}
