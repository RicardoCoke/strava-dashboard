package app.stravadashboard.domain.weight

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Where the weight is heading (feature 032, R4): an ordinary least-squares line over the last 28 days, extended 14 days
 * past today, ± the 1-σ prediction interval (floored at 0.1 kg), so the band widens with distance.
 */
object WeightProjection {
    /** Unrounded lower..upper per date from today to today + 14; empty with too few or too close weigh-ins. */
    fun band(
        weighIns: List<WeighIn>,
        today: LocalDate,
    ): Map<LocalDate, ClosedFloatingPointRange<Double>> {
        val fit = weighIns.filter { it.date in today.minusDays(WeightPolicy.FIT_DAYS - 1)..today }
        val xs = fit.map { ChronoUnit.DAYS.between(today, it.date).toDouble() }
        if (fit.size < WeightPolicy.MIN_FIT_WEIGH_INS || xs.max() - xs.min() < WeightPolicy.MIN_FIT_SPAN_DAYS) {
            return emptyMap()
        }
        val ys = fit.map { it.weight.value }
        val n = fit.size
        val xMean = xs.average()
        val yMean = ys.average()
        val sxx = xs.sumOf { (it - xMean) * (it - xMean) }
        val slope = xs.indices.sumOf { (xs[it] - xMean) * (ys[it] - yMean) } / sxx
        val intercept = yMean - slope * xMean
        val residuals = xs.indices.sumOf { (ys[it] - (intercept + slope * xs[it])).let { r -> r * r } }
        val scatter = sqrt(residuals / (n - 2))
        return (0..WeightPolicy.PROJECTION_DAYS).associate { d ->
            val centre = intercept + slope * d
            val spread = sqrt(1 + 1.0 / n + (d - xMean) * (d - xMean) / sxx)
            val half = max(WeightPolicy.MIN_BAND_HALF_WIDTH_KG, scatter * spread)
            today.plusDays(d) to (centre - half)..(centre + half)
        }
    }
}
