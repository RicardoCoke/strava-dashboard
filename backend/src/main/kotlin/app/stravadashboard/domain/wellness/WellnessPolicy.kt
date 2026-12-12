package app.stravadashboard.domain.wellness

import app.stravadashboard.domain.SyncPolicy
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The fixed numbers and pure scheduling rules of the wellness card (feature 015). */
object WellnessPolicy {
    /** Days in the chart series, so the dashboard's 90-day graph range has data (028). */
    const val HISTORY_DAYS = 90

    /** The days `latest`, its flags and `daysWithData` look at; the chart shows these by default. */
    const val WINDOW_DAYS = 84
    const val BASELINE_DAYS = 7
    const val MIN_BASELINE_VALUES = 3

    /** Rows older than today minus this are pruned; 120 so a 90-day Recovery history has its 30-day baselines (023). */
    const val RETENTION_DAYS = 120L
    const val REFETCH_DAYS = 6L
    const val RHR_FLAG_BPM = 5.0
    const val HRV_FLAG_FRACTION = 0.15
    const val HIGH_LOAD_FORM = -10.0
    val WELLNESS_INTERVAL: Duration = SyncPolicy.SYNC_INTERVAL

    /** How long to wait after a 429 without a usable `Retry-After`. */
    val RATE_LIMIT_FALLBACK: Duration = Duration.ofMinutes(15)

    fun isDue(
        state: WellnessState,
        now: Instant,
    ): Boolean {
        val rateLimited = state.retryAfter?.let { now < it } ?: false
        val waited = state.lastAttemptAt?.let { now >= it.plus(WELLNESS_INTERVAL) } ?: true
        return !rateLimited && waited
    }

    /**
     * The first fetch, and a one-off backfill while [WellnessState.historyDays] is below retention, cover today − 120
     * to today; later ones start 6 days before the last success, capped.
     */
    fun fetchRange(
        state: WellnessState,
        today: LocalDate,
        zone: ZoneId,
    ): ClosedRange<LocalDate> {
        val earliest = today.minusDays(RETENTION_DAYS)
        val backfilled = (state.historyDays ?: 0) >= RETENTION_DAYS
        val fromLastSuccess =
            state.lastSuccessAt
                ?.takeIf { backfilled }
                ?.atZone(zone)
                ?.toLocalDate()
                ?.minusDays(REFETCH_DAYS)
        val oldest = fromLastSuccess?.let { maxOf(it, earliest) } ?: earliest
        return minOf(oldest, today)..today
    }

    fun pruneCutoff(today: LocalDate): LocalDate = today.minusDays(RETENTION_DAYS)
}
