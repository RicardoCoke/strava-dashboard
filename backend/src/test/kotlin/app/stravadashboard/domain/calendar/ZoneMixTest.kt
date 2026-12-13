package app.stravadashboard.domain.calendar

import kotlin.test.Test
import kotlin.test.assertEquals

class ZoneMixTest {
    @Test
    fun `R8 - zone mix rule and boundaries`() {
        val cases =
            listOf(
                ZoneTime(0, 0, 0) to null,
                ZoneTime(5400, 300, 0) to ZoneMix.BASE,
                // Exactly 90 % easy.
                ZoneTime(5400, 600, 0) to ZoneMix.BASE,
                ZoneTime(7000, 500, 1000) to ZoneMix.POLARIZED,
                ZoneTime(8000, 1500, 500) to ZoneMix.PYRAMID,
                ZoneTime(6000, 3000, 1000) to ZoneMix.THRESHOLD,
                // Exactly 25 % subT.
                ZoneTime(6000, 2000, 0) to ZoneMix.THRESHOLD,
                // H = M is not Polarized, and M is 20 %.
                ZoneTime(3000, 1000, 1000) to ZoneMix.PYRAMID,
                ZoneTime(1000, 0, 4000) to ZoneMix.POLARIZED,
            )
        cases.forEach { (time, expected) -> assertEquals(expected, ZoneMix.of(time), "$time") }
    }
}
