package app.stravadashboard.domain.gym

/** Puts parsed tabs together into workouts with their blocks and working sets per muscle group (feature 036). */
object GymWorkouts {
    const val AT_HOME = "At home"

    /** "Leg workouts for running - At home.csv", "At home.csv" and "at-home.csv" are the At home file. */
    fun isAtHomeFile(fileName: String): Boolean = lettersOnly(baseName(fileName)).endsWith("athome")

    /** Each workout, with the At home rows (when there are any) as one final block. */
    fun build(
        workouts: List<GymSheet>,
        atHome: GymSheet?,
    ): List<GymWorkout> {
        val homeBlock = atHome?.let { block(AT_HOME, it.rows) }
        return workouts.map { sheet -> workout(sheet, blocks(sheet.rows) + listOfNotNull(homeBlock)) }
    }

    /** Consecutive rows with the same Block form one block; a name that comes back later starts a new one. */
    private fun blocks(rows: List<GymRow>): List<GymBlock> {
        val runs = mutableListOf<MutableList<GymRow>>()
        for (row in rows) {
            val current = runs.lastOrNull()
            if (current != null && current.last().block == row.block) current += row else runs += mutableListOf(row)
        }
        return runs.map { block(it.first().block, it) }
    }

    private fun block(
        name: String,
        rows: List<GymRow>,
    ): GymBlock {
        val exercises = rows.map(::exercise)
        val working = exercises.filter { it.group != null }.takeIf { it.isNotEmpty() }
        return GymBlock(
            name = name,
            groupLabel =
                working
                    ?.mapNotNull { it.group }
                    ?.distinct()
                    ?.sorted()
                    ?.joinToString(" + ") { it.label },
            sets = working?.sumOf { it.sets ?: 0 },
            exercises = exercises,
        )
    }

    private fun exercise(row: GymRow): GymExercise =
        if (MuscleGroups.isWarmUp(row.block)) {
            GymExercise(row, group = null, sets = null)
        } else {
            GymExercise(row, MuscleGroups.classify(row.name), WorkingSets.count(row.prescription))
        }

    private fun workout(
        sheet: GymSheet,
        blocks: List<GymBlock>,
    ): GymWorkout {
        val exercises = blocks.flatMap { it.exercises }
        val muscles =
            MuscleGroup.entries.mapNotNull { group ->
                val sets = exercises.filter { it.group == group }.sumOf { it.sets ?: 0 }
                if (sets > 0) group to sets else null
            }
        return GymWorkout(sheet.title, sheet.subtitle, muscles, muscles.sumOf { it.second }, blocks)
    }
}
