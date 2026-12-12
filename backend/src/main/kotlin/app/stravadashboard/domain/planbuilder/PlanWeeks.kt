package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.trainingplan.Kilometres
import app.stravadashboard.domain.trainingplan.roundTwoDecimals
import java.time.DayOfWeek

/** One day as the CSV writer and the preview need it (027 R8, AC10.3, AC10.4). */
internal data class BuiltDay(
    val dayOfWeek: DayOfWeek,
    val note: String?,
    val raceCell: String,
    val text: String,
    val easyMinutes: Int,
    val subtMinutes: Int,
    val km: Double,
    val am: SlotResult?,
    val pm: SlotResult?,
    val issues: List<PlanIssue>,
)

internal data class BuiltWeek(
    val days: List<BuiltDay>,
    val km: Double,
    val easyPercent: Double,
    val subtPercent: Double,
) {
    fun toPreview(): WeekPreview =
        WeekPreview(
            distance = Kilometres(km),
            easyPercent = easyPercent,
            subtPercent = subtPercent,
            days =
                days.map {
                    DayPreview(Kilometres(it.km), it.am?.km?.let(::Kilometres), it.pm?.km?.let(::Kilometres))
                },
        )
}

/** Works out every slot, day and week of the draft (027 R7, R8). */
internal object PlanWeeks {
    private const val PERCENT = 100.0
    private const val RACE_ALONE = "A race must be the only session of its day."

    /** [number] is 1-based, for the issues. */
    fun build(
        number: Int,
        week: DraftWeek,
        paces: ResolvedPaces,
    ): BuiltWeek {
        val days = week.days.mapIndexed { i, day -> buildDay(number, DayOfWeek.of(i + 1), day, paces) }
        val slots = days.flatMap { listOfNotNull(it.am, it.pm) }
        val runningEasy = slots.sumOf { it.runningEasyMinutes }
        val runningSubt = slots.sumOf { it.subtMinutes }
        val running = runningEasy + runningSubt
        val subtPercent = if (running == 0) 0.0 else roundTwoDecimals(runningSubt * PERCENT / running)
        val easyPercent = if (running == 0) 0.0 else roundTwoDecimals(PERCENT - subtPercent)
        return BuiltWeek(days, roundTwoDecimals(days.sumOf { it.km }), easyPercent, subtPercent)
    }

    private fun buildDay(
        week: Int,
        dayOfWeek: DayOfWeek,
        day: DraftDay,
        paces: ResolvedPaces,
    ): BuiltDay {
        val am = slot(day.am, day.pm, paces)
        val pm = slot(day.pm, day.am, paces)
        val slots = listOfNotNull(am, pm)
        val race = slots.firstOrNull { it.type == SessionType.RACE }
        val text =
            when {
                race != null -> ""
                pm == null -> am?.text.orEmpty()
                else -> listOfNotNull("AM", am?.text).joinToString(" ") + " | PM ${pm.text}"
            }
        val issues =
            listOf(Slot.AM to am, Slot.PM to pm).mapNotNull { (slot, result) ->
                result?.issue?.let { PlanIssue(week, dayOfWeek, slot, null, it) }
            }
        return BuiltDay(
            dayOfWeek = dayOfWeek,
            note = day.note?.trim()?.ifEmpty { null },
            raceCell = race?.text.orEmpty(),
            text = text,
            easyMinutes = slots.sumOf { it.easyMinutes },
            subtMinutes = slots.sumOf { it.subtMinutes },
            km = roundTwoDecimals(slots.sumOf { it.km ?: 0.0 }),
            am = am,
            pm = pm,
            issues = issues,
        )
    }

    private fun slot(
        session: DraftSession?,
        other: DraftSession?,
        paces: ResolvedPaces,
    ): SlotResult? =
        session?.let {
            val alone = if (it.type == SessionType.RACE && other != null) RACE_ALONE else null
            PlanSessions.compute(it, paces, alone)
        }
}
