package app.stravadashboard.api

import app.stravadashboard.domain.weather.DailyWeather
import app.stravadashboard.domain.weather.DayWeather
import app.stravadashboard.domain.weather.WeatherCondition
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

// All forecast values here are invented.
class RunWeatherDtosTest {
    private val date = LocalDate.of(2026, 12, 14)

    private fun dto(daily: DailyWeather?) = DayWeather(date, WeatherCondition.SUN, null, daily).toDto()

    @Test
    fun `031 R10 - temperature, wind and compass rounding`() {
        val full = dto(DailyWeather(date, 3.6, 10.5, 17.5, 312.0))
        assertEquals(listOf(4, 11, 18, 312), listOf(full.tempMinC, full.tempMaxC, full.windKmh, full.windFromDeg))
        assertEquals("NW", full.windFrom)

        val empty = dto(DailyWeather(date, null, null, null, null))
        assertEquals(
            listOf(null, null, null, null),
            listOf(empty.tempMinC, empty.tempMaxC, empty.windKmh, empty.windFromDeg),
        )
        assertEquals(null, empty.windFrom)
        assertEquals(null, dto(null).windFrom)
    }

    @Test
    fun `031 R10 - compass boundaries`() {
        assertEquals(listOf("N", "N", "NE", "NW", "N"), listOf(0, 22, 23, 337, 338).map(::compassPoint))
        val almostNorth = dto(DailyWeather(date, null, null, null, 359.6))
        assertEquals(0, almostNorth.windFromDeg)
        assertEquals("N", almostNorth.windFrom)
    }
}
