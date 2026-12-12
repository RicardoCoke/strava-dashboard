package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.trainingplan.Kilometres
import java.time.DayOfWeek
import java.time.LocalDate

// A plan being built on the plan builder page, and what the builder works out from it
// (docs/features/027-plan-builder/specs.md).

enum class SessionType { EASY, LONG, SUBT, RACE, BIKE, SWIM, GYM }

enum class Slot { AM, PM }

/** Numbers as the page sent them: km in km, every other field in minutes; a type ignores fields it doesn't use. */
data class DraftSession(
    val type: SessionType,
    val km: Double?,
    val minutes: Double?,
    val wuCdMinutes: Double?,
    val reps: Double?,
    val repMinutes: Double?,
)

/** [am] or [pm] null is an empty slot; a day with both empty is a rest day. */
data class DraftDay(
    val note: String?,
    val am: DraftSession?,
    val pm: DraftSession?,
)

/** Monday to Sunday, always 7 days. */
data class DraftWeek(
    val days: List<DraftDay>,
)

/** Pace fields as typed (`m:ss` or `h:mm:ss`), `""` when blank; [min] and [max] only count when [isRange]. */
data class DraftPace(
    val label: String,
    val isRange: Boolean,
    val target: String,
    val min: String,
    val max: String,
)

/** [weeks] run from week 1 to the race week. */
data class PlanDraft(
    val raceDate: LocalDate?,
    val paces: List<DraftPace>,
    val weeks: List<DraftWeek>,
)

/** A slot issue has [week], [day] and [slot]; a pace issue has [pace]; a plan issue has none of them. */
data class PlanIssue(
    val week: Int?,
    val day: DayOfWeek?,
    val slot: Slot?,
    val pace: String?,
    val message: String,
)

/** [amKm] and [pmKm] are null for an empty slot or one that can't be worked out. */
data class DayPreview(
    val distance: Kilometres,
    val amKm: Kilometres?,
    val pmKm: Kilometres?,
)

data class WeekPreview(
    val distance: Kilometres,
    val easyPercent: Double,
    val subtPercent: Double,
    val days: List<DayPreview>,
)

/** [csv] and [fileName] are set exactly when [issues] is empty. */
data class PlanPreview(
    val startDate: LocalDate?,
    val weeks: List<WeekPreview>,
    val issues: List<PlanIssue>,
    val csv: String?,
    val fileName: String?,
)
