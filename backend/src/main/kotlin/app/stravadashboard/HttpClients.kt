package app.stravadashboard

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import kotlinx.serialization.json.Json

private const val CONNECT_TIMEOUT_MS = 5_000L
private const val REQUEST_TIMEOUT_MS = 15_000L

/**
 * The client for calls to Garmin, Open-Meteo and Withings. The Ktor `Logging` plugin is deliberately not installed: it
 * would log API keys, tokens, coordinates and health values.
 */
fun httpClient(
    engine: HttpClientEngine,
    decodesJson: Boolean = true,
): HttpClient =
    HttpClient(engine) {
        if (decodesJson) install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

/** An [httpClient] with its own Java engine, unless a test passes one; both close when the application stops. */
internal fun Application.managedHttpClient(
    engine: HttpClientEngine?,
    decodesJson: Boolean = true,
): HttpClient {
    // Java (JDK HttpClient), not CIO: CIO's own TLS stack fails the handshake with Garmin's servers.
    val ownEngine = if (engine == null) Java.create() else null
    val http = httpClient(engine ?: requireNotNull(ownEngine), decodesJson)
    monitor.subscribe(ApplicationStopped) {
        http.close()
        ownEngine?.close()
    }
    return http
}
