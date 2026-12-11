package app.stravadashboard.api

import app.stravadashboard.domain.rings.RingsService
import app.stravadashboard.domain.rings.SickAnswer
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val HISTORY_RANGES = setOf(7, 30, 90)
private val SICK_ANSWERS = mapOf("yes" to SickAnswer.YES, "no" to SickAnswer.NO, "dismissed" to SickAnswer.DISMISSED)

fun Route.ringsRoutes(service: RingsService) {
    get("/api/rings") {
        call.respond(service.get().toDto())
    }
    get("/api/rings/history") {
        val days =
            call.request.queryParameters["days"]
                ?.toIntOrNull()
                ?.takeIf { it in HISTORY_RANGES }
        if (days == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse.INVALID_DAYS)
        } else {
            call.respond(service.history(days).toHistoryDto())
        }
    }
    post("/api/rings/sick-days") {
        if (!call.hasValidXsrfToken()) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse.XSRF_INVALID)
            return@post
        }
        val request = parseSickAnswer(call.receiveText())
        if (request == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse.INVALID_SICK_ANSWER)
            return@post
        }
        val saved = service.answerSick(request.first, request.second)
        if (saved) {
            call.respond(HttpStatusCode.NoContent)
        } else {
            call.respond(HttpStatusCode.Conflict, ErrorResponse.SICK_DAY_NOT_ASKED)
        }
    }
}

/** Null unless the body is `{"date":"YYYY-MM-DD","answer":"yes|no|dismissed"}`. Pure parsing, so no cancellation. */
private fun parseSickAnswer(body: String): Pair<LocalDate, SickAnswer>? =
    runCatching {
        val request = Json.decodeFromString<SickDayAnswerRequest>(body)
        SICK_ANSWERS[request.answer]?.let { LocalDate.parse(request.date) to it }
    }.getOrNull()
