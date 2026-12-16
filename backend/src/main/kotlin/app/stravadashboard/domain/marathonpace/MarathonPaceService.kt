package app.stravadashboard.domain.marathonpace

import app.stravadashboard.config.MarathonPaceSetting
import app.stravadashboard.domain.ports.RunRepository
import app.stravadashboard.domain.trainingplan.TrainingPlanResult
import app.stravadashboard.domain.trainingplan.TrainingPlanService
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

sealed interface MarathonPaceResult {
    data object NotConfigured : MarathonPaceResult

    data object InvalidConfig : MarathonPaceResult

    data class Ready(
        val report: MpReport,
    ) : MarathonPaceResult
}

/**
 * Checks the config, then computes MP km per build week from the local store. The build is as long as the plan, or
 * [MarathonPaceVolume.BUILD_WEEKS] without a readable one. Never calls Garmin.
 */
class MarathonPaceService(
    private val setting: MarathonPaceSetting,
    private val buildStart: LocalDate,
    private val plan: TrainingPlanService,
    private val runs: RunRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun get(): MarathonPaceResult =
        when (setting) {
            MarathonPaceSetting.NotConfigured -> MarathonPaceResult.NotConfigured
            MarathonPaceSetting.Invalid -> MarathonPaceResult.InvalidConfig
            is MarathonPaceSetting.Valid -> compute(MpGoal(setting.pace))
        }

    private suspend fun compute(goal: MpGoal): MarathonPaceResult {
        val today = LocalDate.now(clock.withZone(zone))
        val calendar = (plan.get() as? TrainingPlanResult.Ready)?.calendar
        val weeks = calendar?.weeks?.size ?: MarathonPaceVolume.BUILD_WEEKS
        return MarathonPaceResult.Ready(MarathonPaceVolume.compute(runs.findAll(), goal, buildStart, today, weeks))
    }
}
