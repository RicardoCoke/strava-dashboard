package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.module
import app.stravadashboard.testsupport.GarminFake
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.fixedClock
import app.stravadashboard.testsupport.gymFixture
import app.stravadashboard.testsupport.testConfig
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// Workout A is the user's sample export (no names, HR or location); everything else here is invented.
class GymRoutesTest {
    private val dir: Path = Files.createTempDirectory("gym-routes")
    private val garmin = GarminFake()

    private fun app(
        config: AppConfig = testConfig().copy(gymWorkoutsDir = dir.toString()),
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application { module(config, fixedClock(), TEST_ZONE, garminEngine = garmin.engine) }
        block()
    }

    private fun write(
        name: String,
        text: String,
    ) {
        Files.writeString(dir.resolve(name), text)
    }

    private fun compact(json: String): String = Json.parseToJsonElement(json).toString()

    @Test
    fun `R7 - sample gives exact JSON`() {
        write("Leg workouts for running - Workout A.csv", gymFixture("workout-a.csv"))
        app {
            val response = browser().get("/api/gym")
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(compact(SAMPLE_JSON), compact(response.bodyAsText()))
        }
    }

    @Test
    fun `R7 - unset or empty folder gives empty list`() {
        app(testConfig()) { assertEquals("""{"workouts":[]}""", browser().get("/api/gym").bodyAsText()) }
        app { assertEquals("""{"workouts":[]}""", browser().get("/api/gym").bodyAsText()) }
    }

    @Test
    fun `R7 - unreadable gives 503`() {
        app(testConfig().copy(gymWorkoutsDir = dir.resolve("missing").toString())) {
            val response = browser().get("/api/gym")
            assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
            assertEquals(
                """{"error":"gym_unavailable","message":"The gym workout files could not be read."}""",
                response.bodyAsText(),
            )
        }
    }

    @Test
    fun `R7 - invalid gives 422 with reason`() {
        write("Workout A.csv", "Title\nBlock,Exercise,Sets × reps\n,Secret squat,3 × 5")
        app {
            val response = browser().get("/api/gym")
            assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
            assertEquals(
                """{"error":"gym_invalid","message":"Workout A.csv: row 3 has no Block"}""",
                response.bodyAsText(),
            )
        }
    }

    @Test
    fun `R7 - no external calls`() {
        write("Workout A.csv", gymFixture("workout-a.csv"))
        app {
            assertEquals(HttpStatusCode.OK, browser().get("/api/gym").status)
            assertTrue(garmin.requests.isEmpty())
        }
    }

    @Test
    fun `R7 - only GET exists`() {
        write("Workout A.csv", gymFixture("workout-a.csv"))
        app {
            val browser = browser()
            for (response in listOf(browser.post("/api/gym"), browser.put("/api/gym"), browser.delete("/api/gym"))) {
                assertNotEquals(HttpStatusCode.OK, response.status)
                assertFalse("workouts" in response.bodyAsText())
            }
        }
    }

    private companion object {
        // The contract in docs/features/036-gym-tab/specs.md, for a folder holding only the sample.
        val SAMPLE_JSON =
            """
            {"workouts":[{"title":"Workout A","subtitle":"Heavy + vertical · ~45 min","totalSets":25,
            "muscles":[{"group":"legs","label":"Legs","sets":9},{"group":"calf","label":"Calf","sets":8},
            {"group":"plyo","label":"Plyo","sets":8}],
            "blocks":[
            {"name":"Warm-up","groupLabel":null,"sets":null,"exercises":[
            {"name":"Leg swings + walking lunges","group":"warmup","groupLabel":"Warm-up","prescription":"10/leg each",
            "load":null,"rest":null,"cue":"Easy, open up range of motion"},
            {"name":"A-skips","group":"warmup","groupLabel":"Warm-up","prescription":"2 × 20 m","load":null,
            "rest":"Walk back","cue":"Light and quick"},
            {"name":"Easy pogos","group":"warmup","groupLabel":"Warm-up","prescription":"2 × 20 s","load":null,
            "rest":"30 s","cue":"Primer for the plyos"}]},
            {"name":"Plyos","groupLabel":"Plyo","sets":8,"exercises":[
            {"name":"Pogo hops","group":"plyo","groupLabel":"Plyo","prescription":"3 × 20 s","load":"Bodyweight",
            "rest":"45 s","cue":"Stiff ankles, minimal ground contact"},
            {"name":"Box jump","group":"plyo","groupLabel":"Plyo","prescription":"3 × 4","load":"Bodyweight",
            "rest":"60 s","cue":"Step down, reset before each rep"},
            {"name":"Single-leg hop in place","group":"plyo","groupLabel":"Plyo","prescription":"2 × 8/leg",
            "load":"Bodyweight","rest":"45 s","cue":"Quiet landings, knee tracking over toes"}]},
            {"name":"Strength","groupLabel":"Legs","sets":9,"exercises":[
            {"name":"Back squat (or goblet)","group":"legs","groupLabel":"Legs","prescription":"3 × 5","load":null,
            "rest":"2 min","cue":"RPE 7–8"},
            {"name":"Romanian deadlift","group":"legs","groupLabel":"Legs","prescription":"3 × 6","load":null,
            "rest":"2 min","cue":"Hips back, neutral spine"},
            {"name":"Bulgarian split squat","group":"legs","groupLabel":"Legs","prescription":"3 × 8/leg","load":null,
            "rest":"90 s","cue":"Dumbbells in hands"}]},
            {"name":"Calves","groupLabel":"Calf","sets":8,"exercises":[
            {"name":"Standing calf iso (knee straight)","group":"calf","groupLabel":"Calf",
            "prescription":"5 × 4 reps × 4 s hold","load":"90% 1RM","rest":"90 s",
            "cue":"Smith or calf machine. Rise to mid-range (heel ~2 cm up), hold 4 s, lower, repeat"},
            {"name":"Seated calf raise (soleus)","group":"calf","groupLabel":"Calf","prescription":"3 × 12","load":null,
            "rest":"60 s","cue":"Full range: 2 s up, 1 s pause at the top, 2 s down"}]}]}]}
            """.trimIndent()
    }
}
