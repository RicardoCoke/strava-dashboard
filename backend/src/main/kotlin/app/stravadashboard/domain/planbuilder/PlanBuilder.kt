package app.stravadashboard.domain.planbuilder

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Works out a plan draft: start date, km, totals, issues and, when there are none, the CSV (027). */
object PlanBuilder {
    fun preview(draft: PlanDraft): PlanPreview {
        val sessions = draft.weeks.flatMap { week -> week.days.flatMap { listOfNotNull(it.am, it.pm) } }
        val needsEasy =
            sessions.any {
                it.type == SessionType.EASY ||
                    it.type == SessionType.LONG ||
                    (it.type == SessionType.SUBT && (it.wuCdMinutes ?: 0.0) > 0)
            }
        val paces = PlanPaces.resolve(draft.paces, needsEasy, needsHm = sessions.any { it.type == SessionType.SUBT })
        val weeks = draft.weeks.mapIndexed { i, week -> PlanWeeks.build(i + 1, week, paces) }
        val issues = planIssues(draft) + paces.issues + weeks.flatMap { week -> week.days.flatMap { it.issues } }
        val csv = if (issues.isEmpty()) PlanCsvWriter.write(paces.header, weeks) else null
        return PlanPreview(
            startDate = draft.raceDate?.let { startDate(it, draft.weeks.size) },
            weeks = weeks.map { it.toPreview() },
            issues = issues,
            csv = csv,
            fileName = csv?.let { "training-plan-${draft.raceDate}.csv" },
        )
    }

    /** Monday of the race week, minus the weeks before it (027 AC2.1). */
    fun startDate(
        raceDate: LocalDate,
        weekCount: Int,
    ): LocalDate = raceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weekCount - 1L)

    /** The race date, and a Race on its weekday in the race week with none after it (027 AC6.4). */
    private fun planIssues(draft: PlanDraft): List<PlanIssue> {
        val raceDate = draft.raceDate ?: return listOf(planIssue("Enter the race date."))
        val raceDay = raceDate.dayOfWeek
        val raceWeek =
            draft.weeks
                .lastOrNull()
                ?.days
                .orEmpty()
        val hasRace = { day: DraftDay -> day.am?.type == SessionType.RACE || day.pm?.type == SessionType.RACE }
        val weekday = raceDay.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return listOfNotNull(
            if (raceWeek.getOrNull(raceDay.ordinal)?.let(hasRace) == true) {
                null
            } else {
                planIssue("Add a Race session on $weekday of the race week (the race date).")
            },
            if (raceWeek.drop(raceDay.ordinal + 1).any(hasRace)) {
                planIssue("Remove the Race session after the race date in the race week.")
            } else {
                null
            },
        )
    }

    private fun planIssue(message: String): PlanIssue = PlanIssue(null, null, null, null, message)
}
