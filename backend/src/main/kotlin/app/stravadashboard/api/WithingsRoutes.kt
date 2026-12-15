package app.stravadashboard.api

import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.withings.WithingsConnector
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/**
 * The Withings consent round trip (feature 033): two browser navigations without `X-Person`, so they resolve to
 * Ricardo, the only person these routes exist for. The callback always goes back to the Weight tab; the outcome shows
 * in `GET /api/weight`. `POST /api/withings/sync` (034) fetches weigh-ins now and answers when that has finished.
 */
fun Route.withingsRoutes(connector: WithingsConnector) {
    get("/api/withings/connect") { call.redirectUncached(connector.start()) }
    get("/api/withings/callback") {
        val query = call.request.queryParameters
        connector.finish(query["code"], query["state"], query["error"])
        call.redirectUncached("/weight")
    }
    post("/api/withings/sync") {
        if (!call.hasValidXsrfToken()) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse.XSRF_INVALID)
            return@post
        }
        when (val result = connector.resync()) {
            is WeightFetchResult.Ok -> call.respond(HttpStatusCode.NoContent)
            is WeightFetchResult.Failed ->
                if (result.result == WellnessFetchResult.KeyRejected) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse.WITHINGS_NOT_CONNECTED)
                } else {
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse.WITHINGS_UNAVAILABLE)
                }
        }
    }
}

private suspend fun ApplicationCall.redirectUncached(url: String) {
    response.header(HttpHeaders.CacheControl, "no-store")
    respondRedirect(url)
}
