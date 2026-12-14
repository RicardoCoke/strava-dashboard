package app.stravadashboard.api

import app.stravadashboard.withings.WithingsConnector
import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * The Withings consent round trip (feature 033). Both are browser navigations without `X-Person`, so they resolve to
 * Ricardo, the only person they exist for. The callback always goes back to the Weight tab; the outcome shows in
 * `GET /api/weight`.
 */
fun Route.withingsRoutes(connector: WithingsConnector) {
    get("/api/withings/connect") { call.redirectUncached(connector.start()) }
    get("/api/withings/callback") {
        val query = call.request.queryParameters
        connector.finish(query["code"], query["state"], query["error"])
        call.redirectUncached("/weight")
    }
}

private suspend fun ApplicationCall.redirectUncached(url: String) {
    response.header(HttpHeaders.CacheControl, "no-store")
    respondRedirect(url)
}
