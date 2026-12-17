package app.stravadashboard.domain.gym

import app.stravadashboard.domain.ports.GymFile
import app.stravadashboard.domain.ports.GymFiles
import app.stravadashboard.testsupport.FakeGymSource
import app.stravadashboard.testsupport.captureLogs
import app.stravadashboard.testsupport.gymFixture
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GymServiceTest {
    private fun get(files: GymFiles): GymResult = runBlocking { GymService(FakeGymSource(files)).get() }

    private fun content(vararg files: Pair<String, String>): GymFiles =
        GymFiles.Content(files.map { (name, text) -> GymFile(name, text) })

    private val atHome = "Leg workouts for running - At home.csv" to gymFixture("at-home.csv")

    @Test
    fun `R6 - only at home gives no workouts`() {
        assertEquals(GymResult.Ready(emptyList()), get(content(atHome)))
    }

    @Test
    fun `R6 - two at home files invalid`() {
        assertEquals(
            GymResult.Invalid("More than one At home file."),
            get(
                content(
                    atHome,
                    "at-home.csv" to atHome.second,
                ),
            ),
        )
    }

    @Test
    fun `R6 - workouts in file name order with at home last`() {
        val result =
            get(
                content(
                    // Case-sensitive, "B" would sort before "a".
                    "B workout.csv" to gymFixture("workout-b.csv"),
                    atHome,
                    "a workout.csv" to gymFixture("workout-a.csv"),
                ),
            )
        val workouts = assertIs<GymResult.Ready>(result).workouts
        assertEquals(listOf("Workout A", "Workout B"), workouts.map { it.title })
        assertTrue(workouts.all { it.blocks.last().name == "At home" })
    }

    @Test
    fun `R6 - source results map to gym results`() {
        assertEquals(GymResult.Ready(emptyList()), get(GymFiles.NotConfigured))
        assertEquals(GymResult.Unavailable, get(GymFiles.Unreadable))
        assertEquals(GymResult.Invalid("big.csv is larger than 1 MB."), get(GymFiles.TooLarge("big.csv")))
        val broken = "Block,Exercise\nStrength,Secret squat"
        assertEquals(
            GymResult.Invalid("b.csv: no header row with Block, Exercise and Sets × reps"),
            get(content("c.csv" to broken, "a.csv" to gymFixture("workout-a.csv"), "b.csv" to broken)),
        )
    }

    @Test
    fun `R6 - invalid log has no cell values`() {
        val logs = captureLogs { get(content("w.csv" to "Secret title\nBlock,Exercise,Sets × reps\n,Secret squat,3")) }
        assertTrue("Gym workout file is invalid: w.csv: row 3 has no Block" in logs, logs)
        assertFalse("Secret" in logs)
    }
}
