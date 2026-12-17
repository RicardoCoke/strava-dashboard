package app.stravadashboard.domain.gym

import app.stravadashboard.testsupport.gymRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

// Workout A is the user's sample export; Workout B and At home are invented.
class GymWorkoutsTest {
    private fun sheet(file: String): GymSheet =
        assertIs<GymParseResult.Valid>(GymCsvParser.parse(file, gymRows(file))).sheet

    private val workoutA = sheet("workout-a.csv")

    private fun GymBlock.summary(): Triple<String, String?, Int?> = Triple(name, groupLabel, sets)

    @Test
    fun `R6 - at home file recognised by name`() {
        listOf("Leg workouts for running - At home.csv", "At home.csv", "at-home.CSV").forEach {
            assertTrue(GymWorkouts.isAtHomeFile(it), it)
        }
        listOf("Leg workouts for running - Workout A.csv", "home.csv", "At home extra.csv").forEach {
            assertFalse(GymWorkouts.isAtHomeFile(it), it)
        }
    }

    @Test
    fun `R6 - Workout A totals legs 9 calf 8 plyo 8 total 25`() {
        val workout = GymWorkouts.build(listOf(workoutA), atHome = null).single()
        assertEquals(listOf(MuscleGroup.LEGS to 9, MuscleGroup.CALF to 8, MuscleGroup.PLYO to 8), workout.muscles)
        assertEquals(25, workout.totalSets)
    }

    @Test
    fun `R6 - block summaries and warm-up not counted`() {
        val workout = GymWorkouts.build(listOf(workoutA), atHome = null).single()
        assertEquals(
            listOf(
                Triple("Warm-up", null, null),
                Triple("Plyos", "Plyo", 8),
                Triple("Strength", "Legs", 9),
                Triple("Calves", "Calf", 8),
            ),
            workout.blocks.map { it.summary() },
        )
        assertTrue(
            workout.blocks
                .first()
                .exercises
                .all { it.group == null && it.sets == null },
        )
    }

    @Test
    fun `R6 - repeated block name starts a new block`() {
        val rows =
            listOf(
                "Strength",
                "Strength",
                "Calves",
                "Strength",
            ).map { GymRow(it, "Squat", "3 × 5", null, null, null) }
        val blocks = GymWorkouts.build(listOf(GymSheet("W", null, rows)), atHome = null).single().blocks
        assertEquals(listOf("Strength" to 6, "Calves" to 3, "Strength" to 3), blocks.map { it.name to it.sets })
    }

    @Test
    fun `R6 - at home appended to every workout and counted`() {
        val workouts = GymWorkouts.build(listOf(workoutA, sheet("workout-b.csv")), sheet("at-home.csv"))
        workouts.forEach { assertEquals(Triple("At home", "Legs + Calf", 5), it.blocks.last().summary()) }
        val a = workouts.first()
        assertEquals(listOf(MuscleGroup.LEGS to 11, MuscleGroup.CALF to 11, MuscleGroup.PLYO to 8), a.muscles)
        assertEquals(30, a.totalSets)
        // Workout B: Goblet squat 3 (Legs), Hurdle walkover 2 (Other), plus At home.
        val b = workouts.last()
        assertEquals(listOf(MuscleGroup.LEGS to 5, MuscleGroup.CALF to 3, MuscleGroup.OTHER to 2), b.muscles)
        assertEquals("Legs + Other", b.blocks[1].groupLabel)
    }

    @Test
    fun `R6 - at home warm-up rows not counted`() {
        val rows =
            listOf(
                GymRow("Warm-up", "Leg swings", "2 × 10", null, null, null),
                GymRow("Calves", "Heel raise", "3 × 15", null, null, null),
            )
        val home =
            GymWorkouts
                .build(listOf(workoutA), GymSheet("At home", null, rows))
                .single()
                .blocks
                .last()
        assertEquals(Triple("At home", "Calf", 3), home.summary())
        assertEquals(listOf(null, MuscleGroup.CALF), home.exercises.map { it.group })
    }
}
