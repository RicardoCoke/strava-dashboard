package app.stravadashboard.api

import app.stravadashboard.domain.gym.GymResult
import app.stravadashboard.domain.gym.GymService
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.gymRoutes(service: GymService) {
    get("/api/gym") {
        when (val result = service.get()) {
            GymResult.Unavailable -> call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse.GYM_UNAVAILABLE)
            is GymResult.Invalid ->
                call.respond(HttpStatusCode.UnprocessableEntity, ErrorResponse.gymInvalid(result.reason))
            is GymResult.Ready -> call.respond(result.workouts.toDto())
        }
    }
}
