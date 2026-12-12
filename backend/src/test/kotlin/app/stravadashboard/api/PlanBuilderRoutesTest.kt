package app.stravadashboard.api

import app.stravadashboard.module
import app.stravadashboard.testsupport.GarminFake
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.browser
import app.stravadashboard.testsupport.testConfig
import app.stravadashboard.testsupport.xsrfToken
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Feature 027 R12: the stateless plan builder preview. Invented paces and sessions. */
class PlanBuilderRoutesTest {
    private val garmin = GarminFake()
    private val clock = Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), TEST_ZONE)
    private val invalid = """{"error":"invalid_plan_draft","message":"The plan could not be read."}"""

    private fun app(block: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application { module(testConfig(), clock, TEST_ZONE, garminEngine = garmin.engine) }
            block()
        }

    private suspend fun HttpClient.preview(
        body: String,
        person: String? = null,
        withXsrf: Boolean = true,
    ): HttpResponse {
        val token = xsrfToken()
        return post("/api/plan-builder/preview") {
            if (withXsrf) header(XSRF_HEADER, token)
            person?.let { header("X-Person", it) }
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    private fun session(
        type: String,
        km: String = "null",
        minutes: String = "null",
    ) = """{"type":"$type","km":$km,"minutes":$minutes,"wuCdMinutes":null,"reps":null,"repMinutes":null}"""

    private fun day(
        am: String = "null",
        note: String = "",
    ) = """{"note":"$note","am":$am,"pm":null}"""

    private fun week(days: List<String>) = """{"days":${days.joinToString(",", "[", "]")}}"""

    private val emptyWeek = week(List(7) { day() })
    private val raceWeek =
        week(
            List(2) { day() } + day(session("easy", minutes = "30")) + List(3) { day() } +
                day(session("race", km = "42.2")),
        )
    private val easyPace = """{"label":"Easy","isRange":false,"target":"6:00","min":"","max":""}"""

    private fun body(
        raceDate: String = "2027-04-25",
        paces: String = "[$easyPace]",
        weeks: String = "[$raceWeek]",
    ) = """{"raceDate":"$raceDate","paces":$paces,"weeks":$weeks}"""

    @Test
    fun `R12 - preview returns the exact shape`() =
        app {
            val response = browser().preview(body())
            assertEquals(HttpStatusCode.OK, response.status)
            val empty = """{"distanceKm":0.0,"amKm":null,"pmKm":null}"""
            val days =
                listOf(empty, empty, """{"distanceKm":5.0,"amKm":5.0,"pmKm":null}""", empty, empty, empty) +
                    """{"distanceKm":42.2,"amKm":42.2,"pmKm":null}"""
            val expected =
                """{"startDate":"2027-04-19","weeks":[{"distanceKm":47.2,"easyPercent":100.0,"subtPercent":0.0,""" +
                    """"days":${days.joinToString(",", "[", "]")}}],"issues":[],"csv":"EASY PACE\n0:06:00\n\n"""
            val text = response.bodyAsText()
            assertTrue(text.startsWith(expected), text)
            assertTrue(text.endsWith(""";;;;;;;;;;;;;;;\n","fileName":"training-plan-2027-04-25.csv"}"""), text)
        }

    @Test
    fun `R12 - issues come back with their location`() =
        app {
            val badWeek = week(listOf(day(session("gym"))) + List(6) { day() })
            val text = browser().preview(body(raceDate = "", weeks = "[$badWeek]")).bodyAsText()
            val issues =
                """"issues":[{"week":null,"day":null,"slot":null,"pace":null,"message":"Enter the race date."},""" +
                    """{"week":1,"day":"MONDAY","slot":"am","pace":null,"message":"Enter the minutes."}],""" +
                    """"csv":null,"fileName":null}"""
            assertTrue(text.startsWith("""{"startDate":null,"""), text)
            assertTrue(text.endsWith(issues), text)
        }

    @Test
    fun `R12 - missing xsrf header gives 403`() =
        app {
            listOf(body(), "not json").forEach {
                val response = browser().preview(it, withXsrf = false)
                assertEquals(HttpStatusCode.Forbidden, response.status)
                assertTrue("xsrf_invalid" in response.bodyAsText())
            }
        }

    @Test
    fun `R12 - malformed drafts give 400`() =
        app {
            val label = { name: String -> """{"label":"$name","isRange":false,"target":"","min":"","max":""}""" }
            val bodies =
                listOf(
                    "not json",
                    body() + " ".repeat(MAX_DRAFT_BYTES),
                    """{"raceDate":"2027-04-25","paces":[]}""",
                    body().dropLast(1) + ""","extra":1}""",
                    body(weeks = "\"x\""),
                    body(weeks = "[]"),
                    body(weeks = List(31) { emptyWeek }.joinToString(",", "[", "]")),
                    body(weeks = "[${week(List(6) { day() })}]"),
                    body(weeks = "[${week(listOf(day(session("run", minutes = "30"))) + List(6) { day() })}]"),
                    body(raceDate = "25/04/2027"),
                    body(raceDate = "2027-02-30"),
                    body(weeks = "[${week(listOf(day(note = "x".repeat(61))) + List(6) { day() })}]"),
                    body(weeks = "[${week(listOf(day(note = "a\\nb")) + List(6) { day() })}]"),
                    body(paces = (1..11).joinToString(",", "[", "]") { label("P$it") }),
                    body(paces = "[${label(" ")}]"),
                    body(paces = "[${label("x".repeat(21))}]"),
                    body(paces = "[${label("Easy")},${label("easy")}]"),
                )
            val browser = browser()
            bodies.forEachIndexed { i, body ->
                val response = browser.preview(body)
                assertEquals(HttpStatusCode.BadRequest, response.status, "case $i")
                assertEquals(invalid, response.bodyAsText(), "case $i")
            }
            // The limits themselves are fine.
            val thirty = List(29) { emptyWeek } + raceWeek
            assertEquals(HttpStatusCode.OK, browser.preview(body(weeks = thirty.joinToString(",", "[", "]"))).status)
        }

    @Test
    fun `R12 - same answer for either person and for unconfigured marina`() =
        app {
            val browser = browser()
            val answers = listOf(null, "ricardo", "marina").map { browser.preview(body(), person = it) }
            answers.forEach { assertEquals(HttpStatusCode.OK, it.status) }
            assertEquals(1, answers.map { it.bodyAsText() }.distinct().size)
        }

    @Test
    fun `R12 - preview stores and logs nothing`() {
        val marker = "invented-note-7731"
        val noted = week(listOf(day(note = marker)) + List(6) { day() })
        val logged =
            captureLogs {
                app {
                    val response = browser().preview(body(weeks = "[$noted,$raceWeek]"))
                    assertEquals(HttpStatusCode.OK, response.status)
                    assertTrue(marker in response.bodyAsText())
                }
            }
        assertTrue(garmin.requests.isEmpty())
        assertFalse(marker in logged)
        assertFalse("EASY PACE" in logged)
    }

    private fun captureLogs(block: () -> Unit): String {
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        root.addAppender(appender)
        try {
            block()
        } finally {
            root.detachAppender(appender)
        }
        return appender.list.joinToString("\n") { it.formattedMessage + (it.throwableProxy?.message ?: "") }
    }
}
