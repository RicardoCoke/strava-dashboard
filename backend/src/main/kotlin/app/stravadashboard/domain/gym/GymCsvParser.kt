package app.stravadashboard.domain.gym

/**
 * Reads one tab exported from the gym sheet (feature 036): an optional title row, a header row found by its column
 * names, then one exercise per row. Reasons name the file and a row number, never a cell value.
 */
object GymCsvParser {
    private const val BLOCK = "block"
    private const val EXERCISE = "exercise"
    private const val SETS = "setsxreps"
    private const val REST = "rest"
    private const val LOAD = "load"
    private const val NOTES = "notes"
    private val REQUIRED = listOf(BLOCK, EXERCISE, SETS)
    private val NO_VALUE = setOf("-", "–", "—")

    // "Workout B — Light + horizontal": a dash with whitespace on both sides, so "Warm-up drills" stays whole.
    private val TITLE_SPLIT = Regex("""\s+[—–-]\s+""")

    fun parse(
        fileName: String,
        rows: List<List<String>>,
    ): GymParseResult {
        val headerAt = rows.indexOfFirst { row -> row.map(::columnName).containsAll(REQUIRED) }
        return if (headerAt < 0) {
            invalid(fileName, "no header row with Block, Exercise and Sets × reps")
        } else {
            sheet(fileName, rows, headerAt)
        }
    }

    private fun sheet(
        fileName: String,
        rows: List<List<String>>,
        headerAt: Int,
    ): GymParseResult {
        val columns = rows[headerAt].map(::columnName)
        val parsed = mutableListOf<GymRow>()
        for (index in headerAt + 1 until rows.size) {
            val cells = rows[index]
            val name = text(cells, columns, EXERCISE) ?: continue
            // A blank Block is a merged cell in the sheet: the row belongs to the block above it.
            val block =
                text(cells, columns, BLOCK) ?: parsed.lastOrNull()?.block
                    ?: return invalid(fileName, "row ${index + 1} has no Block")
            parsed +=
                GymRow(
                    block = block,
                    name = name,
                    prescription = value(cells, columns, SETS),
                    load = value(cells, columns, LOAD),
                    rest = value(cells, columns, REST),
                    cue = value(cells, columns, NOTES),
                )
        }
        return if (parsed.isEmpty()) {
            invalid(fileName, "no exercises")
        } else {
            val (title, subtitle) = title(rows.subList(0, headerAt), fileName)
            GymParseResult.Valid(GymSheet(title, subtitle, parsed))
        }
    }

    /** The first non-blank cell above the header, split at its first spaced dash; else the file name. */
    private fun title(
        above: List<List<String>>,
        fileName: String,
    ): Pair<String, String?> {
        val cell = above.firstNotNullOfOrNull { row -> row.firstOrNull { it.isNotBlank() } }
        val parts = cell?.trim()?.split(TITLE_SPLIT, limit = 2).orEmpty()
        val title = parts.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: baseName(fileName)
        return title to parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun columnName(cell: String): String = cell.lowercase().replace('×', 'x').filterNot { it.isWhitespace() }

    /** The trimmed cell of [column], or null when blank or the column is missing. */
    private fun text(
        cells: List<String>,
        columns: List<String>,
        column: String,
    ): String? = cells.getOrNull(columns.indexOf(column))?.trim()?.takeIf { it.isNotEmpty() }

    /** As [text], with a lone dash also meaning "no value". */
    private fun value(
        cells: List<String>,
        columns: List<String>,
        column: String,
    ): String? = text(cells, columns, column)?.takeUnless { it in NO_VALUE }

    private fun invalid(
        fileName: String,
        reason: String,
    ): GymParseResult = GymParseResult.Invalid("$fileName: $reason")
}
