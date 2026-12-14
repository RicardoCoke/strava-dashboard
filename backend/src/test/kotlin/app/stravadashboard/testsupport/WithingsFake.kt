package app.stravadashboard.testsupport

import app.stravadashboard.config.WithingsSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf

// All ids, secrets, tokens, codes and weights here are invented; 192.0.2.10 is a documentation-only address.

val WITHINGS_SETTINGS =
    WithingsSettings("invented-id", "invented-secret", "http://192.0.2.10:8080/api/withings/callback")

/** Answers one Withings call from its form. */
typealias Handler = suspend (Map<String, String>) -> WithingsFake.Answer

/** One recorded Withings call. */
class WithingsRequest(
    val url: String,
    val authorization: String?,
    val form: Map<String, String>,
)

/**
 * An in-memory Withings API: [token] answers the token endpoint (exchange and refresh), [measures] the measure
 * endpoint; both get the call's form. Every call is recorded, with its form.
 */
class WithingsFake {
    val calls = mutableListOf<WithingsRequest>()
    var token: Handler = { Answer(tokenJson("invented-access-1", "invented-refresh-1")) }
    var measures: Handler = { Answer(measuresJson()) }

    class Answer(
        val body: String,
        val status: HttpStatusCode = HttpStatusCode.OK,
    )

    val engine =
        MockEngine { request ->
            val form = (request.body as? FormDataContent)?.formData?.toMap().orEmpty()
            calls += WithingsRequest(request.url.toString(), request.headers[HttpHeaders.Authorization], form)
            val answer =
                when (request.url.encodedPath) {
                    "/v2/oauth2" -> token(form)
                    "/measure" -> measures(form)
                    else -> Answer("", HttpStatusCode.NotFound)
                }
            respond(answer.body, answer.status, headersOf(HttpHeaders.ContentType, "application/json"))
        }

    val tokenCalls: List<WithingsRequest> get() = calls.filter { it.url.endsWith("/v2/oauth2") }
    val measureCalls: List<WithingsRequest> get() = calls.filter { it.url.endsWith("/measure") }
}

private fun Parameters.toMap(): Map<String, String> = names().associateWith { requireNotNull(get(it)) }

fun tokenJson(
    access: String,
    refresh: String,
    expiresIn: Long = 10_800,
): String =
    """{"status":0,"body":{"userid":"invented-user","access_token":"$access","refresh_token":"$refresh",""" +
        """"scope":"user.metrics","expires_in":$expiresIn,"token_type":"Bearer"}}"""

/** A Withings error answer, with the `body` Withings sends then. */
fun statusJson(status: Int): String = """{"status":$status,"body":{},"error":"invented error"}"""

fun measuresJson(
    vararg groups: String,
    more: String = "0",
    offset: Int = 0,
): String =
    """{"status":0,"body":{"updatetime":1796800000,"timezone":"Europe/Amsterdam",""" +
        """"measuregrps":[${groups.joinToString(",")}],"more":$more,"offset":$offset}}"""

/** One measure group holding one measure of [value] × 10^[unit]; type 1 is weight. */
@Suppress("LongParameterList")
fun measureGroup(
    date: Long,
    value: Long,
    unit: Int = -3,
    type: Int = 1,
    attrib: Int = 0,
    category: Int = 1,
): String =
    """{"grpid":$date,"attrib":$attrib,"date":$date,"created":$date,"modified":$date,"category":$category,""" +
        """"deviceid":"invented-device","measures":[{"value":$value,"type":$type,"unit":$unit,"algo":0,"fm":3}]}"""
