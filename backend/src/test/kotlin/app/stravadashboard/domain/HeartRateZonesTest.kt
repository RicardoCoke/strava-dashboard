package app.stravadashboard.domain

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import kotlin.test.Test
import kotlin.test.assertEquals

class HeartRateZonesTest {
    private val zones = HeartRateZones(Bpm(175))

    @Test
    fun `035 R13 - seven zones from LTHR`() {
        assertEquals(
            listOf(
                HeartRateZone("Recovery", "0–84%", "0–146"),
                HeartRateZone("Aerobic", "84–89%", "147–155"),
                HeartRateZone("Tempo", "90–94%", "156–164"),
                HeartRateZone("SubThreshold", "95–99%", "165–173"),
                HeartRateZone("SuperThreshold", "100–102%", "174–178"),
                HeartRateZone("Aerobic Capacity", "103–105%", "179–183"),
                HeartRateZone("Anaerobic", "106%+", "184+"),
            ),
            zones.zones,
        )
        assertEquals(
            listOf("0–134", "135–142", "143–150", "151–158", "159–163", "164–167", "168+"),
            HeartRateZones(Bpm(160)).zones.map { it.bpmRange },
        )
    }

    @Test
    fun `035 R13 - every boundary bpm falls in the zone its range says`() {
        val firstAndLast = listOf(0, 146, 147, 155, 156, 164, 165, 173, 174, 178, 179, 183, 184, 220)
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6), firstAndLast.map(zones::indexOf))
        assertEquals(listOf(94, 78, 91), listOf(165, 137, 159).map(zones::percentOf))
    }

    @Test
    fun `035 R14 - seconds per zone add up to the histogram`() {
        val histogram = HrHistogram(mapOf(140 to 1800, 150 to 600, 160 to 300, 170 to 200, 172 to 40, 176 to 60))
        assertEquals(listOf(1800, 600, 300, 240, 60, 0, 0), zones.seconds(histogram))
    }
}
