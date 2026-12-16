package app.stravadashboard.api

import app.stravadashboard.config.AppConfig
import app.stravadashboard.config.LthrSetting
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.module
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRunRepository
import app.stravadashboard.testsupport.GarminFake
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.summary
import app.stravadashboard.testsupport.testConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Feature 030: the weekly distance bars' zones and split in GET /api/dashboard/running. Invented data.
class WeeklyZonesRoutesTest {
    // Saturday 2026-10-31.
    private val now = Instant.parse("2026-10-31T10:00:00Z")
    private val garmin = GarminFake()

    private fun app(
        lthr: LthrSetting,
        block: suspend ApplicationTestBuilder.(AppConfig) -> Unit,
    ) {
        val config = testConfig().copy(lthr = lthr)
        testApplication {
            application { module(config, Clock.fixed(now, TEST_ZONE), TEST_ZONE, garminEngine = garmin.engine) }
            block(config)
        }
    }

    /** A 10 km run on Fri 2026-10-30, all of it at 140 bpm. */
    private fun seedRun(config: AppConfig) =
        runBlocking {
            val runs = ExposedRunRepository(DatabaseFactory.connect(config.dbPath))
            runs.upsertSummaries(listOf(summary(500, Instant.parse("2026-10-30T07:00:00Z"))))
            runs.saveHrHistogram(
                ActivityId(500),
                HrHistogramResult(HrHistogramStatus.COMPUTED, HrHistogram(mapOf(140 to 3000))),
                now,
            )
        }

    private suspend fun HttpClient.json(path: String): JsonObject =
        Json.parseToJsonElement(get(path).bodyAsText()).jsonObject

    private fun JsonObject.weekly(): JsonObject = getValue("weeklyDistance").jsonObject

    @Test
    fun `035 R15 - dashboard carries the seven zones and the km in each`() =
        app(LthrSetting.Valid(Bpm(175))) { config ->
            val browser = browser().also { seedRun(config) }
            val weekly = browser.json("/api/dashboard/running").weekly()

            val zones = weekly.getValue("zones").jsonObject
            assertEquals(7, zones.getValue("zones").jsonArray.size)
            assertEquals(
                "Zones from LTHR 175 bpm: Z1 Recovery 0–146 · Z2 Aerobic 147–155 · Z3 Tempo 156–164 · " +
                    "Z4 SubThreshold 165–173 · Z5 SuperThreshold 174–178 · Z6 Aerobic Capacity 179–183 · " +
                    "Z7 Anaerobic 184+",
                zones.getValue("label").jsonPrimitive.content,
            )
            // The load formula keeps its three zones (035 R17).
            assertTrue("easy < 153" in browser.get("/api/training-load").bodyAsText())
            assertEquals(setOf("weeks", "zones"), weekly.keys)
            val weeks = weekly.getValue("weeks").jsonArray
            val split = weeks.last().jsonObject.getValue("zoneSplit")
            assertEquals(
                Json.parseToJsonElement(
                    """{"zoneKm":[10.0,0.0,0.0,0.0,0.0,0.0,0.0],"noHrKm":0.0,
                       "zonePercents":[100,0,0,0,0,0,0],"noHrPercent":0}""",
                ),
                split,
            )
        }

    @Test
    fun `030 R6 - without a valid LTHR zones and splits are null`() =
        listOf(LthrSetting.NotConfigured, LthrSetting.Invalid).forEach { lthr ->
            app(lthr) { config ->
                val weekly = browser().also { seedRun(config) }.json("/api/dashboard/running").weekly()

                assertEquals(JsonNull, weekly["zones"], "$lthr")
                val weeks = weekly.getValue("weeks").jsonArray.map { it.jsonObject }
                assertEquals(14, weeks.size)
                weeks.forEach { assertEquals(JsonNull, it["zoneSplit"], "$lthr") }
                assertEquals("10.0", weeks.last()["distanceKm"].toString())
            }
        }
}
