package app.stravadashboard.api

import app.stravadashboard.domain.calendar.CalendarBuilder
import app.stravadashboard.testsupport.run
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

// All run data here is invented.
class CalendarDtosTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test
    fun `031 R5 - km, moving time and HR per run`() {
        val runs =
            listOf(
                run(id = 1, date = today, distanceMeters = 10_049.0, movingSeconds = 3010, heartRate = 144.5),
                // A pending detail: moving time 0 and no HR show as missing, not as 0:00 or 0 bpm.
                run(id = 2, date = today, distanceMeters = 10_050.0, movingSeconds = 0, heartRate = null),
                run(id = 3, date = today, heartRate = 0.0, laps = null),
            )
        val dtos =
            CalendarBuilder
                .build(runs, null, today, 1)
                .toDto()
                .weeks
                .flatMap { it.days }
                .flatMap { it.runs }
                .sortedBy { it.id }

        assertEquals(listOf(10.0, 10.1, 10.0), dtos.map { it.distanceKm })
        assertEquals(listOf(3010, null, null), dtos.map { it.movingTimeSeconds })
        assertEquals(listOf(145, null, null), dtos.map { it.averageHeartRateBpm })
    }
}
