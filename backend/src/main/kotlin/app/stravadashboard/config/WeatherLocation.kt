package app.stravadashboard.config

/** A place to fetch the forecast for (feature 018). */
data class WeatherLocation(
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0

        /**
         * `<prefix>_LATITUDE` and `<prefix>_LONGITUDE`. Null when both are unset; a partial or invalid pair stops the
         * app at startup.
         */
        fun parse(
            env: Map<String, String>,
            prefix: String,
        ): WeatherLocation? {
            val (latitudeKey, longitudeKey) = "${prefix}_LATITUDE" to "${prefix}_LONGITUDE"
            if (env[latitudeKey].isNullOrBlank() && env[longitudeKey].isNullOrBlank()) return null
            return WeatherLocation(
                coordinate(latitudeKey, env[latitudeKey], MAX_LATITUDE),
                coordinate(longitudeKey, env[longitudeKey], MAX_LONGITUDE),
            )
        }

        private fun coordinate(
            key: String,
            text: String?,
            limit: Double,
        ): Double =
            requireNotNull(text?.trim()?.toDoubleOrNull()?.takeIf { it in -limit..limit }) {
                "$key must be a number between -$limit and $limit (both coordinates must be set)"
            }
    }
}
