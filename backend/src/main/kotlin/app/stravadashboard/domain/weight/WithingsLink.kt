package app.stravadashboard.domain.weight

import java.time.Instant

/** Ricardo's Withings OAuth tokens (feature 033). [toString] prints none of them. */
data class WithingsTokens(
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAt: Instant,
) {
    override fun toString(): String = "WithingsTokens(<redacted>)"
}

/** Once a link exists, Withings is the weight source, also when Withings rejected the tokens (033 R6). */
sealed interface WithingsLink {
    data class Connected(
        val tokens: WithingsTokens,
    ) : WithingsLink

    data object Disconnected : WithingsLink
}

enum class WithingsStatus { NOT_CONNECTED, CONNECTED, DISCONNECTED }
