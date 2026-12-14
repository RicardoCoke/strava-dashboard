package app.stravadashboard.api

import app.stravadashboard.domain.weight.WeightPolicy
import app.stravadashboard.domain.weight.WeightService
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.weightRoutes(service: WeightService) {
    get("/api/weight") {
        val days =
            call.request.queryParameters["days"]
                ?.toIntOrNull()
                ?.takeIf { it in WeightPolicy.RANGES }
        if (days == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse.INVALID_WEIGHT_DAYS)
        } else {
            call.respond(service.history(days).toDto())
        }
    }
}
