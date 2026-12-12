package app.stravadashboard.api

import app.stravadashboard.domain.planbuilder.PlanBuilder
import app.stravadashboard.domain.planbuilder.PlanDraft
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json

const val MAX_DRAFT_BYTES = 262_144

/** Not per person: the draft comes in the body and nothing is read or stored (027 R12). */
fun Route.planBuilderRoutes() {
    post("/api/plan-builder/preview") {
        if (!call.hasValidXsrfToken()) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse.XSRF_INVALID)
            return@post
        }
        // One byte over the limit is enough to know the body is too large, without reading the rest.
        val body = call.receiveChannel().readRemaining(MAX_DRAFT_BYTES + 1L).readByteArray()
        val draft = if (body.size > MAX_DRAFT_BYTES) null else parseDraft(body.decodeToString())
        if (draft == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse.INVALID_PLAN_DRAFT)
        } else {
            call.respond(PlanBuilder.preview(draft).toDto())
        }
    }
}

/** Null when the body isn't a valid draft. Pure parsing, so no cancellation to rethrow. */
private fun parseDraft(body: String): PlanDraft? =
    runCatching { Json.decodeFromString<PlanPreviewRequest>(body).toDomain() }.getOrNull()
