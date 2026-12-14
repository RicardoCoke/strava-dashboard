package app.stravadashboard.domain.weight

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The fixed numbers and fetch rules of the weight tracker (feature 032). */
object WeightPolicy {
    val RANGES = setOf(7, 30, 60, 90)
    const val RETENTION_DAYS = 120L
    const val REFETCH_DAYS = 6L
    const val TREND_HALF_WINDOW_DAYS = 3L
    const val FIT_DAYS = 28L
    const val PROJECTION_DAYS = 14L
    const val MIN_FIT_WEIGH_INS = 4
    const val MIN_FIT_SPAN_DAYS = 14L
    const val MIN_BAND_HALF_WIDTH_KG = 0.1

    /** The first fetch covers today − 120 to today; later ones start 6 days before the last success, capped. */
    fun fetchRange(
        lastSuccessAt: Instant?,
        today: LocalDate,
        zone: ZoneId,
    ): ClosedRange<LocalDate> {
        val earliest = pruneCutoff(today)
        val oldest =
            lastSuccessAt
                ?.atZone(zone)
                ?.toLocalDate()
                ?.minusDays(REFETCH_DAYS)
                ?.let { maxOf(it, earliest) } ?: earliest
        return minOf(oldest, today)..today
    }

    fun pruneCutoff(today: LocalDate): LocalDate = today.minusDays(RETENTION_DAYS)
}
