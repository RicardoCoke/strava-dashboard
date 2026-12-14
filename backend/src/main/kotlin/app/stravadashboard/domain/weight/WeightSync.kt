package app.stravadashboard.domain.weight

import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.domain.wellness.WellnessFetchStatus
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Refreshes the weigh-in cache from Garmin (feature 032, R2), as a step of the wellness refresh. A failure keeps the
 * cached rows; only statuses and counts are logged, never weights or dates.
 */
class WeightSync(
    private val source: WeightSource,
    private val repo: WeightRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    /** Returns when to retry after a 429, otherwise null. */
    suspend fun refresh(today: LocalDate): Instant? {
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
