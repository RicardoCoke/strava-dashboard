package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.model.SECONDS_PER_MINUTE
import java.util.Locale

/** Writes the plan CSV in the format `TrainingPlanParser` reads (004; 027 AC10.1–AC10.5). */
internal object PlanCsvWriter {
    private const val COLUMNS = 16
    private const val SECONDS_PER_HOUR = 3600
    private const val RACE_WEEK_LABEL = "RACE WEEK"

    fun write(
        paces: List<HeaderPace>,
        weeks: List<BuiltWeek>,
    ): String {
        val blocks =
            weeks.flatMapIndexed { i, week ->
                weekBlock(if (i == weeks.lastIndex) RACE_WEEK_LABEL else "WEEK ${i + 1}", week)
            }
        return (paceHeader(paces) + blocks).joinToString("") { row -> row.joinToString(";") { quote(it) } + "\n" }
    }

    /** Title, value and range-target rows; a range takes two columns (min, max). */
    private fun paceHeader(paces: List<HeaderPace>): List<List<String>> {
        if (paces.isEmpty()) return emptyList()
        val titles = paces.flatMap { if (it.isRange) listOf("${title(it)} (min-max)", "") else listOf(title(it)) }
        val values = paces.flatMap { if (it.isRange) listOf(time(it.min), time(it.max)) else listOf(time(it.target)) }
        val targets = paces.flatMap { if (it.isRange) listOf(time(it.target), "") else listOf("") }
        return listOf(titles, values, targets, emptyRow())
    }

    private fun title(pace: HeaderPace): String = "${pace.label.uppercase()} PACE"

    /** Week header, type, session, EASY, SUBT and VOLUME rows, then a separator; each day takes two columns. */
    private fun weekBlock(
        label: String,
        week: BuiltWeek,
    ): List<List<String>> {
        fun row(
            first: String,
            second: String,
            primary: (BuiltDay) -> String,
            secondary: (BuiltDay) -> String = { "" },
        ): List<String> = listOf(first, second) + week.days.flatMap { listOf(primary(it), secondary(it)) }
        return listOf(
            row(label, "", { day -> day.dayOfWeek.name + day.note?.let { " ($it)" }.orEmpty() }),
            row("", "", { it.raceCell }),
            row("", "", { "" }, { it.text }),
            row("EASY", decimal(week.easyPercent), { it.easyMinutes.toString() }),
            row("SUBT", decimal(week.subtPercent), { it.subtMinutes.toString() }),
            row("VOLUME [km]", decimal(week.km), { decimal(it.km) }),
            emptyRow(),
        )
    }

    private fun emptyRow(): List<String> = List(COLUMNS) { "" }

    /** "0:06:00" for 360 s/km; "" when absent. */
    private fun time(seconds: Int?): String =
        seconds
            ?.let {
                val minutes = it % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
                String.format(Locale.ROOT, "%d:%02d:%02d", it / SECONDS_PER_HOUR, minutes, it % SECONDS_PER_MINUTE)
            }.orEmpty()

    /** Two decimals with the plan's decimal comma: "54,56". */
    private fun decimal(value: Double): String = String.format(Locale.ROOT, "%.2f", value).replace('.', ',')

    private fun quote(cell: String): String =
        if (';' in cell || '"' in cell) "\"" + cell.replace("\"", "\"\"") + "\"" else cell
}
