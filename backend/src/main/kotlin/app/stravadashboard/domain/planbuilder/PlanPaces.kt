package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.trainingplan.PlanHeaderParser

/** A pace row as the CSV header gets it, in seconds per km. */
internal data class HeaderPace(
    val label: String,
    val isRange: Boolean,
    val target: Int?,
    val min: Int?,
    val max: Int?,
) {
    /** The target, or the middle of the range when there is none (027 R7). */
    val conversionSeconds: Double?
        get() = target?.toDouble() ?: if (min != null && max != null) (min + max) / 2.0 else null
}

/** [easy] and [hm] are the conversion paces in seconds per km, null when that row is blank or has an issue. */
internal data class ResolvedPaces(
    val header: List<HeaderPace>,
    val easy: Double?,
    val hm: Double?,
    val issues: List<PlanIssue>,
)

/** Checks the pace rows and picks the Easy and HM conversion paces (027 AC6.3, R7, AC10.2). */
internal object PlanPaces {
    const val MIN_PACE_SECONDS = 120
    const val MAX_PACE_SECONDS = 900
    private const val EASY = "Easy"
    private const val HM = "HM"
    private const val BAD_PACE = "Enter paces as m:ss, from 2:00 to 15:00 per km."
    private const val BOTH_ENDS = "Enter both ends of the range."
    private const val FASTER_FIRST = "Put the faster pace first."
    private const val NEED_EASY = "Enter the Easy pace: it turns minutes into km."
    private const val NEED_HM = "Enter the HM pace: it turns SubT reps into km."

    fun resolve(
        paces: List<DraftPace>,
        needsEasy: Boolean,
        needsHm: Boolean,
    ): ResolvedPaces {
        val needed = listOfNotNull(if (needsEasy) EASY to NEED_EASY else null, if (needsHm) HM to NEED_HM else null)
        val neededMessage = { label: String ->
            needed.firstOrNull { it.first.equals(label, ignoreCase = true) }?.second
        }
        val rowIssues =
            paces.mapNotNull { row ->
                val message = if (isBlank(row)) neededMessage(row.label) else problem(row)
                message?.let { issue(row.label, it) }
            }
        // A needed row the page didn't send counts as blank.
        val missingIssues =
            needed
                .filter { (label, _) -> paces.none { it.label.equals(label, ignoreCase = true) } }
                .map { (label, message) -> issue(label, message) }
        val header = paces.filter { !isBlank(it) && problem(it) == null }.map(::toHeader)
        val conversion = { label: String ->
            header.firstOrNull { it.label.equals(label, ignoreCase = true) }?.conversionSeconds
        }
        return ResolvedPaces(header, conversion(EASY), conversion(HM), rowIssues + missingIssues)
    }

    private fun isBlank(row: DraftPace): Boolean = fields(row).all { it.isBlank() }

    private fun fields(row: DraftPace): List<String> =
        if (row.isRange) listOf(row.min, row.max, row.target) else listOf(row.target)

    private fun problem(row: DraftPace): String? {
        val min = seconds(row.min)
        val max = seconds(row.max)
        return when {
            fields(row).any { it.isNotBlank() && seconds(it) == null } -> BAD_PACE
            row.isRange && (row.min.isBlank() || row.max.isBlank()) -> BOTH_ENDS
            row.isRange && min != null && max != null && min > max -> FASTER_FIRST
            else -> null
        }
    }

    /** Whole seconds per km, or null when blank, unreadable or outside 2:00–15:00. */
    private fun seconds(text: String): Int? =
        PlanHeaderParser.parsePaceSeconds(text)?.value?.takeIf { it in MIN_PACE_SECONDS..MAX_PACE_SECONDS }

    private fun toHeader(row: DraftPace): HeaderPace =
        HeaderPace(
            label = row.label,
            isRange = row.isRange,
            target = seconds(row.target),
            min = if (row.isRange) seconds(row.min) else null,
            max = if (row.isRange) seconds(row.max) else null,
        )

    private fun issue(
        label: String,
        message: String,
    ): PlanIssue = PlanIssue(week = null, day = null, slot = null, pace = label, message = message)
}
