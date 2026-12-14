package app.stravadashboard.config

import java.net.URI

/** Ricardo's Withings developer app (feature 033). [toString] prints nothing of it. */
data class WithingsSettings(
    val clientId: String,
    val clientSecret: String,
    val redirectUri: String,
) {
    override fun toString(): String = "WithingsSettings(<redacted>)"

    companion object {
        private val KEYS = listOf("WITHINGS_CLIENT_ID", "WITHINGS_CLIENT_SECRET", "WITHINGS_REDIRECT_URI")

        /** Null when none of the three is set; all three or none, and messages never quote a value (AC1.3). */
        fun parse(env: Map<String, String>): WithingsSettings? {
            val values = KEYS.map { env[it]?.trim()?.takeIf(String::isNotEmpty) }
            if (values.all { it == null }) return null
            val (id, secret, uri) =
                values.map {
                    requireNotNull(it) {
                        "WITHINGS_CLIENT_ID, WITHINGS_CLIENT_SECRET and WITHINGS_REDIRECT_URI must be set together " +
                            "(see .env.example)"
                    }
                }
            require(isHttpUrl(uri)) { "WITHINGS_REDIRECT_URI must be an absolute http(s) URL" }
            return WithingsSettings(id, secret, uri)
        }

        private fun isHttpUrl(text: String): Boolean {
            val uri = runCatching { URI(text) }.getOrNull() ?: return false
            return uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrEmpty()
        }
    }
}
