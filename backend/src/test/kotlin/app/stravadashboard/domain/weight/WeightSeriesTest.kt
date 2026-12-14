package app.stravadashboard.domain.weight

import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.weighIn
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// All weights here are invented.
class WeightSeriesTest {
    private val today = WEIGHT_TODAY

    private fun build(
        weighIns: List<WeighIn>,
        days: Long,
    ) = WeightSeries.build(weighIns, today.minusDays(days - 1), today)

    @Test
    fun `R3 - range plus 14 days ascending`() {
        val days = build(emptyList(), 30)
        assertEquals(44, days.size)
        assertEquals(LocalDate.of(2026, 11, 10), days.first().date)
        assertEquals(LocalDate.of(2026, 12, 23), days.last().date)
        assertEquals(days.map { it.date }.sorted().distinct(), days.map { it.date })
        assertEquals(LocalDate.of(2026, 12, 3), build(emptyList(), 7).first().date)
        assertEquals(listOf(21, 74, 104), listOf(7L, 60L, 90L).map { build(emptyList(), it).size })
    }

    @Test
    fun `R3 - weigh-in on its day, null after today`() {
        val days = build(listOf(weighIn(0, 82.14), weighIn(2, 82.5)), 7).associateBy { it.date }
        assertEquals(82.14, days.getValue(today).weight?.value)
        assertNull(days.getValue(today.minusDays(1)).weight)
        assertNull(days.getValue(today.plusDays(1)).weight)
        assertNull(days.getValue(today.plusDays(1)).trendKg)
    }

    @Test
    fun `R3 - centred 7-day trend`() {
        // D = today - 5: D-3 = 83.0, D-1 = 82.0, D+2 = 82.6 and D+4 = 90.0 (outside the window).
        val weighIns = listOf(weighIn(8, 83.0), weighIn(6, 82.0), weighIn(3, 82.6), weighIn(1, 90.0))
        val trend = build(weighIns, 30).single { it.date == today.minusDays(5) }.trendKg
        assertEquals(82.533, requireNotNull(trend), 0.001)
        // Today's window stops at today: only today - 1 and today - 3 count.
        assertEquals(86.3, requireNotNull(build(weighIns, 30).single { it.date == today }.trendKg), 0.001)
    }

    @Test
    fun `R3 - trend uses weigh-ins before range start`() {
        val rangeStart = today.minusDays(6)
        val weighIns = listOf(WeighIn(rangeStart.minusDays(2), Kg(80.0)))
        assertEquals(80.0, build(weighIns, 7).first().trendKg)
        val week = build(weighIns, 7).associate { it.date to it.trendKg }
        val quarter = build(weighIns, 90).associate { it.date to it.trendKg }
        week.forEach { (date, trend) -> assertEquals(quarter[date], trend) }
    }

    @Test
    fun `R3 - no nearby weigh-in is a gap`() {
        val days = build(listOf(weighIn(20, 83.0)), 30).associateBy { it.date }
        assertEquals(83.0, days.getValue(today.minusDays(17)).trendKg)
        assertNull(days.getValue(today.minusDays(16)).trendKg)
        assertNull(days.getValue(today).trendKg)
    }
}
