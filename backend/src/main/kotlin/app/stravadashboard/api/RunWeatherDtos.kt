package app.stravadashboard.api

import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.weather.DayWeather
import app.stravadashboard.domain.weather.WeatherCondition
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

private const val FULL_CIRCLE_DEG = 360
private const val COMPASS_STEP_DEG = 45.0
private val COMPASS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

@Serializable
data class RunWeatherResponse(
    val days: List<RunWeatherDayDto>,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RunWeatherDayDto(
    val date: String,
    val condition: String,
    // Always in the JSON: "rainMm": null on dry days.
    @EncodeDefault val rainMm: Double? = null,
    // 031: the day's temperature and wind; always in the JSON, null when the forecast has none.
    val tempMinC: Int?,
    val tempMaxC: Int?,
    val windKmh: Int?,
    val windFromDeg: Int?,
    val windFrom: String?,
)

fun DayWeather.toDto(): RunWeatherDayDto {
    val windFromDeg = daily?.windFromDeg?.let { Math.floorMod(roundHalfUpToInt(it), FULL_CIRCLE_DEG) }
    return RunWeatherDayDto(
        date = date.toString(),
        condition =
            when (condition) {
                WeatherCondition.SUN -> "sun"
                WeatherCondition.CLOUD -> "cloud"
                WeatherCondition.RAIN -> "rain"
            },
        rainMm = rainMm,
        tempMinC = daily?.tempMinC?.let(::roundHalfUpToInt),
        tempMaxC = daily?.tempMaxC?.let(::roundHalfUpToInt),
        windKmh = daily?.windMaxKmh?.let(::roundHalfUpToInt),
        windFromDeg = windFromDeg,
        windFrom = windFromDeg?.let { compassPoint(it) },
    )
}

/** The 8-point compass label of a direction in degrees (031 AC10.4: 22 → N, 23 → NE, 338 → N). */
internal fun compassPoint(degrees: Int): String =
    COMPASS[Math.floorMod(roundHalfUpToInt(degrees / COMPASS_STEP_DEG), COMPASS.size)]
