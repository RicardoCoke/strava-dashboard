package app.stravadashboard.domain.gym

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MuscleGroupsTest {
    @Test
    fun `R5 - keywords at word start in plyo, calf, legs order`() {
        val cases =
            mapOf(
                "Pogo hops" to MuscleGroup.PLYO,
                "Box jump" to MuscleGroup.PLYO,
                "Single-leg hop in place" to MuscleGroup.PLYO,
                "Back squat (or goblet)" to MuscleGroup.LEGS,
                "Romanian deadlift" to MuscleGroup.LEGS,
                "Bulgarian split squat" to MuscleGroup.LEGS,
                "Standing calf iso (knee straight)" to MuscleGroup.CALF,
                "Seated calf raise (soleus)" to MuscleGroup.CALF,
                "Jump squat" to MuscleGroup.PLYO,
                "Single-leg calf raise" to MuscleGroup.CALF,
                "GLUTE BRIDGE" to MuscleGroup.LEGS,
                // The names in the real Workout B and At home tabs.
                "Lateral line hops" to MuscleGroup.PLYO,
                "Broad jump" to MuscleGroup.PLYO,
                "Split squat jumps" to MuscleGroup.PLYO,
                "Single-leg pogos" to MuscleGroup.PLYO,
                "Trap-bar deadlift" to MuscleGroup.LEGS,
                "Step-ups (knee-height box)" to MuscleGroup.LEGS,
                "Single-leg RDL" to MuscleGroup.LEGS,
                "Seated calf iso (knee bent, soleus)" to MuscleGroup.CALF,
                "Single-leg calf raise off a step" to MuscleGroup.CALF,
                "Front plank" to MuscleGroup.CORE,
                "Side plank" to MuscleGroup.CORE,
                "Copenhagen plank" to MuscleGroup.CORE,
                "Pallof press" to MuscleGroup.CORE,
            )
        cases.forEach { (name, group) -> assertEquals(group, MuscleGroups.classify(name), name) }
    }

    @Test
    fun `R5 - unknown names are other`() {
        // "rdl" inside "Hurdle" doesn't start a word.
        assertEquals(MuscleGroup.OTHER, MuscleGroups.classify("Hurdle walkover"))
        // A shin exercise: no group of its own, so it shows as Other.
        assertEquals(MuscleGroup.OTHER, MuscleGroups.classify("Tibialis raises"))
    }

    @Test
    fun `R5 - warm-up block names`() {
        listOf("Warm-up", "Warm up", "WARMUP drills", " warm-up ").forEach { assertTrue(MuscleGroups.isWarmUp(it), it) }
        listOf("Plyos", "Strength", "Cool-down").forEach { assertFalse(MuscleGroups.isWarmUp(it), it) }
    }
}
