package app.stravadashboard.withings

import app.stravadashboard.config.WithingsSettings
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.domain.wellness.WellnessPolicy
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.ParametersBuilder
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import org.slf4j.LoggerFactory
import java.io.IOException
import java.time.Clock
import java.time.Instant

private const val CONNECT_TIMEOUT_MS = 5_000L
private const val REQUEST_TIMEOUT_MS = 15_000L

/**
 * The one HTTP client for Withings (feature 033). The Ktor `Logging` plugin is deliberately not installed: it would
 * log the client secret, the tokens and the weights. Bodies are read as text and decoded here, whatever their
 * content type.
 */
fun withingsHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

/** One Withings call: its decoded body, or why it failed. */
internal sealed interface WithingsCall<out T> {
    data class Ok<T>(
        val value: T,
    ) : WithingsCall<T>

    /** The code or token was refused; for a measures call, the access token. */
    data object Rejected : WithingsCall<Nothing>

    data class RateLimited(
        val until: Instant,
    ) : WithingsCall<Nothing>

    data object Unavailable : WithingsCall<Nothing>
}

/**
 * Ricardo's Withings app: the consent URL, the token exchange and refresh, and weight measures. Withings answers
 * almost everything with HTTP 200 and a JSON `status`. Only the call name with the HTTP status, the JSON status or
 * the exception class is logged, never the secret, a token, a code, a URL or a body.
 */
class WithingsClient(
    private val http: HttpClient,
    private val settings: WithingsSettings,
    private val clock: Clock,
) {
    fun authorizeUrl(state: String): String =
        URLBuilder(AUTHORIZE_URL)
            .apply {
                parameters.append("response_type", "code")
                parameters.append("client_id", settings.clientId)
                parameters.append("scope", SCOPE)
                parameters.append("redirect_uri", settings.redirectUri)
                parameters.append("state", state)
            }.buildString()

    internal suspend fun exchange(code: String): WithingsCall<WithingsTokens> =
        tokens("token") {
            append("grant_type", "authorization_code")
            append("code", code)
            append("redirect_uri", settings.redirectUri)
        }

    internal suspend fun refresh(refreshToken: String): WithingsCall<WithingsTokens> =
        tokens("refresh") {
            append("grant_type", "refresh_token")
            append("refresh_token", refreshToken)
        }

    /** Real weight measures (category 1, type 1) dated [start] to [end] inclusive, in epoch seconds. */
    internal suspend fun measures(
        accessToken: String,
        start: Long,
        end: Long,
        offset: Int?,
    ): WithingsCall<WithingsMeasureBody> =
        post(
            "measures",
            MEASURE_URL,
            accessToken,
            MEASURE_REJECTED,
            { json.decodeFromJsonElement<WithingsMeasureBody>(it) },
        ) {
            append("action", "getmeas")
            append("meastype", WEIGHT_TYPE)
            append("category", REAL_MEASURES)
            append("startdate", start.toString())
            append("enddate", end.toString())
            offset?.let { append("offset", it.toString()) }
        }

    private suspend fun tokens(
        name: String,
        grant: ParametersBuilder.() -> Unit,
    ): WithingsCall<WithingsTokens> =
        post(
            name,
            TOKEN_URL,
            null,
            TOKEN_REJECTED,
            { json.decodeFromJsonElement<WithingsTokenBody>(it).toTokens(clock.instant()) },
        ) {
            append("action", "requesttoken")
            append("client_id", settings.clientId)
            append("client_secret", settings.clientSecret)
            grant()
        }

    @Suppress("LongParameterList")
    private suspend fun <T> post(
        name: String,
        url: String,
        bearer: String?,
        rejected: Set<Int>,
        decode: (JsonElement) -> T?,
        form: ParametersBuilder.() -> Unit,
    ): WithingsCall<T> =
        try {
            val response =
                http.submitForm(url, Parameters.build(form)) {
                    bearer?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                }
            map(name, response, rejected, decode)
        } catch (e: IOException) {
            unavailable(name, e)
        } catch (e: IllegalArgumentException) {
            // Bad JSON (a SerializationException) or an unknown host (UnresolvedAddressException); a JSON
            // error can quote the body, so only the class is logged.
            unavailable(name, e)
        }

    private suspend fun <T> map(
        name: String,
        response: HttpResponse,
        rejected: Set<Int>,
        decode: (JsonElement) -> T?,
    ): WithingsCall<T> =
        when {
            response.status == HttpStatusCode.TooManyRequests -> rateLimited()
            !response.status.isSuccess() -> {
                log.warn("Withings {} failed: http={}", name, response.status.value)
                WithingsCall.Unavailable
            }
            else -> answer(name, json.decodeFromString<WithingsResponse>(response.bodyAsText()), rejected, decode)
        }

    private fun <T> answer(
        name: String,
        answer: WithingsResponse,
        rejected: Set<Int>,
        decode: (JsonElement) -> T?,
    ): WithingsCall<T> {
        val status = answer.status
        val value = if (status == OK_STATUS) answer.body?.let(decode) else null
        return when {
            value != null -> WithingsCall.Ok(value)
            status in rejected -> WithingsCall.Rejected
            status == RATE_LIMITED_STATUS -> rateLimited()
            else -> {
                log.warn("Withings {} failed: status={}", name, status)
                WithingsCall.Unavailable
            }
        }
    }

    private fun rateLimited(): WithingsCall<Nothing> =
        WithingsCall.RateLimited(clock.instant().plus(WellnessPolicy.RATE_LIMIT_FALLBACK))

    private fun unavailable(
        name: String,
        e: Exception,
    ): WithingsCall<Nothing> {
        log.warn("Withings {} request failed: {}", name, e::class.simpleName)
        return WithingsCall.Unavailable
    }

    private companion object {
        const val AUTHORIZE_URL = "https://account.withings.com/oauth2_user/authorize2"
        const val TOKEN_URL = "https://wbsapi.withings.net/v2/oauth2"
        const val MEASURE_URL = "https://wbsapi.withings.net/measure"
        const val SCOPE = "user.metrics"
        const val WEIGHT_TYPE = "1"
        const val REAL_MEASURES = "1"
        const val OK_STATUS = 0
        const val RATE_LIMITED_STATUS = 601

        // shortcut: from Withings' status list and community reports, not a real call; build step 2 checks them.
        val MEASURE_REJECTED = setOf(100, 101, 102, 200, 401)

        /** 503 ("invalid params") is what a revoked or expired refresh token gets. */
        val TOKEN_REJECTED = MEASURE_REJECTED + 503
        val json = Json { ignoreUnknownKeys = true }
        val log = LoggerFactory.getLogger(WithingsClient::class.java)
    }
}
