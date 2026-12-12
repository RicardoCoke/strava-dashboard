package app.stravadashboard.api

import kotlinx.serialization.Serializable

// POST /api/plan-builder/preview (docs/features/027-plan-builder/specs.md). No defaults: every key is required.

@Serializable
data class PlanPreviewRequest(
    val raceDate: String,
    val paces: List<DraftPaceDto>,
    val weeks: List<DraftWeekDto>,
)

@Serializable
data class DraftPaceDto(
    val label: String,
    val isRange: Boolean,
    val target: String,
    val min: String,
    val max: String,
)

@Serializable
data class DraftWeekDto(
    val days: List<DraftDayDto>,
)

@Serializable
data class DraftDayDto(
    val note: String,
    val am: DraftSessionDto?,
    val pm: DraftSessionDto?,
)

@Serializable
data class DraftSessionDto(
    val type: String,
    val km: Double?,
    val minutes: Double?,
    val wuCdMinutes: Double?,
    val reps: Double?,
    val repMinutes: Double?,
)

@Serializable
data class PlanPreviewResponse(
    val startDate: String?,
    val weeks: List<WeekPreviewDto>,
    val issues: List<PlanIssueDto>,
    val csv: String?,
    val fileName: String?,
)

@Serializable
data class WeekPreviewDto(
    val distanceKm: Double,
    val easyPercent: Double,
    val subtPercent: Double,
    val days: List<DayPreviewDto>,
)

@Serializable
data class DayPreviewDto(
    val distanceKm: Double,
    val amKm: Double?,
    val pmKm: Double?,
)

@Serializable
data class PlanIssueDto(
    val week: Int?,
    val day: String?,
    val slot: String?,
    val pace: String?,
    val message: String,
)
