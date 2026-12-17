package app.stravadashboard.domain.gym

/** A muscle group a working set counts toward (feature 036). Declaration order is display order. */
enum class MuscleGroup(
    val key: String,
    val label: String,
) {
    LEGS("legs", "Legs"),
    CALF("calf", "Calf"),
    PLYO("plyo", "Plyo"),
    CORE("core", "Core"),
    OTHER("other", "Other"),
}

/** One exercise row of an exported tab, cells as written (dashes and blanks are null). */
data class GymRow(
    val block: String,
    val name: String,
    val prescription: String?,
    val load: String?,
    val rest: String?,
    val cue: String?,
)

/** One parsed tab. */
data class GymSheet(
    val title: String,
    val subtitle: String?,
    val rows: List<GymRow>,
)

/** [group] and [sets] are null for a warm-up row, which never counts. */
data class GymExercise(
    val row: GymRow,
    val group: MuscleGroup?,
    val sets: Int?,
)

/** [groupLabel] and [sets] are null when every row is a warm-up row. */
data class GymBlock(
    val name: String,
    val groupLabel: String?,
    val sets: Int?,
    val exercises: List<GymExercise>,
)

data class GymWorkout(
    val title: String,
    val subtitle: String?,
    val muscles: List<Pair<MuscleGroup, Int>>,
    val totalSets: Int,
    val blocks: List<GymBlock>,
)

sealed interface GymParseResult {
    data class Valid(
        val sheet: GymSheet,
    ) : GymParseResult

    /** [reason] names the file and a row number, never a cell value. */
    data class Invalid(
        val reason: String,
    ) : GymParseResult
}

sealed interface GymResult {
    data object Unavailable : GymResult

    data class Invalid(
        val reason: String,
    ) : GymResult

    data class Ready(
        val workouts: List<GymWorkout>,
    ) : GymResult
}

/** [fileName] without a `.csv` extension in any case. */
internal fun baseName(fileName: String): String =
    if (fileName.endsWith(".csv", ignoreCase = true)) fileName.dropLast(".csv".length) else fileName

/** Lowercase letters only, so "Warm-up", "Warm up" and "WARMUP" compare equal. */
internal fun lettersOnly(text: String): String = text.lowercase().filter { it.isLetter() }
