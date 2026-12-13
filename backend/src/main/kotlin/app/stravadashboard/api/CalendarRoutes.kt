package app.stravadashboard.api

import app.stravadashboard.domain.calendar.CalendarService
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

private val WEEKS_RANGE = 1..52

fun Route.calendarRoutes(service: CalendarService) {
    get("/api/calendar") {
        val weeks =
            call.request.queryParameters["weeks"]
                ?.toIntOrNull()
                ?.takeIf { it in WEEKS_RANGE }
        if (weeks == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse.INVALID_WEEKS)
        } else {
            call.respond(service.get(weeks).toDto())
        }
    }
}
