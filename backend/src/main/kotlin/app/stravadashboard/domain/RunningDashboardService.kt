package app.stravadashboard.domain

import app.stravadashboard.config.LthrSetting
import app.stravadashboard.domain.ports.RunRepository
import app.stravadashboard.domain.trainingload.HrZones
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

data class RunningDashboard(
    val weeks: List<WeekTotal>,
    /** The Training load card's zones; null when the LTHR isn't set or is invalid (030). */
    val zones: HrZones?,
    val heartRate: HrTrendResult,
    val pace: PaceComparisonResult,
    val weekComparison: WeekComparisonResult,
)

/** Builds the dashboard aggregates from the local store only; syncing runs in [BackgroundSync] (feature 009). */
class RunningDashboardService(
    private val runs: RunRepository,
    private val lthr: LthrSetting,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun get(): RunningDashboard {
        val stored = runs.findAll()
        val today = LocalDate.now(clock.withZone(zone))
        val zones = (lthr as? LthrSetting.Valid)?.let { HrZones.of(it.lthr) }
        val weeks = WeeklyDistance.compute(stored, today, zones)
        return RunningDashboard(
            weeks = weeks,
            zones = zones,
            heartRate = HeartRateTrend.compute(stored, today),
            pace = WorkoutPaceComparison.compute(stored, today),
            weekComparison = WeekComparison.compute(stored, weeks, today),
        )
    }
}
