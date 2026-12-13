package app.stravadashboard.domain

import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.trainingload.HrZone
import app.stravadashboard.domain.trainingload.HrZones
import app.stravadashboard.domain.trainingload.TrainingLoadCalculator
import kotlin.math.floor
import kotlin.math.roundToInt

/** Km and share of the week's km per heart-rate zone (030). Km add up to the week's distanceKm. */
data class WeekZoneSplit(
    val easyKm: Double,
    val subtKm: Double,
    val hardKm: Double,
    val noHrKm: Double,
    val easyPercent: Int,
    val subtPercent: Int,
    val hardPercent: Int,
    val noHrPercent: Int,
)

/** Splits each run's distance by that run's own share of heart-rate time per zone, then sums the week. */
object WeeklyZoneSplit {
    private const val METERS_PER_TENTH_KM = 100.0
    private const val TENTHS_PER_KM = 10.0
    private const val PERCENT = 100

    /** Slots are the [HrZone] ordinals (easy, subT, hard) followed by no HR. */
    private val NO_HR = HrZone.entries.size

    fun of(
        runs: List<RunActivity>,
        distanceKm: Double,
        zones: HrZones,
    ): WeekZoneSplit {
        val meters = DoubleArray(NO_HR + 1)
        for (run in runs) {
            val secondsByBpm = TrainingLoadCalculator.countedHistogram(run)?.secondsByBpm.orEmpty()
            val totalSeconds = secondsByBpm.values.sum()
            if (totalSeconds == 0) {
                meters[NO_HR] += run.distance.value
            } else {
                secondsByBpm.forEach { (bpm, seconds) ->
                    meters[zones.zoneOf(bpm).ordinal] += run.distance.value * seconds / totalSeconds
                }
            }
        }
        // distanceKm already has one decimal, so its tenths are exact.
        val totalTenths = (distanceKm * TENTHS_PER_KM).roundToInt()
        val tenths = apportion(meters.map { it / METERS_PER_TENTH_KM }, totalTenths)
        val percents =
            if (totalTenths == 0) {
                List(tenths.size) { 0 }
            } else {
                apportion(tenths.map { it * PERCENT.toDouble() / totalTenths }, PERCENT)
            }
        val km = tenths.map { it / TENTHS_PER_KM }
        return WeekZoneSplit(
            easyKm = km[HrZone.EASY.ordinal],
            subtKm = km[HrZone.SUBT.ordinal],
            hardKm = km[HrZone.HARD.ordinal],
            noHrKm = km[NO_HR],
            easyPercent = percents[HrZone.EASY.ordinal],
            subtPercent = percents[HrZone.SUBT.ordinal],
            hardPercent = percents[HrZone.HARD.ordinal],
            noHrPercent = percents[NO_HR],
        )
    }

    /** Largest remainder: whole numbers adding up to [total]; ties go to the earlier index. */
    fun apportion(
        raw: List<Double>,
        total: Int,
    ): List<Int> {
        val floors = raw.map { floor(it).toInt() }
        val leftover = total - floors.sum()
        require(leftover in 0..raw.size) { "Can't apportion $total over $raw" }
        val bumped =
            raw.indices
                .sortedByDescending { raw[it] - floors[it] }
                .take(leftover)
                .toSet()
        return floors.mapIndexed { i, whole -> if (i in bumped) whole + 1 else whole }
    }
}
