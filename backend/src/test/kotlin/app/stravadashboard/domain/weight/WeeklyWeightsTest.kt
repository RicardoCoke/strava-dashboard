package app.stravadashboard.domain.weight

import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.weighIn
import kotlinx.coroutines.runBlocking
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// All weights here are invented. Today is Wednesday 2026-12-09; its week runs 7 to 13 December.
class WeeklyWeightsTest {
    private val today = WEIGHT_TODAY

    private fun build(
        weighIns: List<WeighIn>,
        days: Long = 30,
        on: LocalDate = today,
    ) = WeeklyWeights.build(weighIns, on.minusDays(days - 1), on)

    @Test
    fun `R5 - weeks overlapping range newest first`() {
        val starts = { days: Long -> build(emptyList(), days).map { it.weekStart.toString() } }
        assertEquals(listOf("2026-12-07", "2026-11-30"), starts(7))
        assertEquals(5, starts(30).size)
        assertEquals("2026-11-09", starts(30).last())
        assertEquals(10, starts(60).size)
        assertEquals("2026-10-05", starts(60).last())
        assertEquals(14, starts(90).size)
        assertEquals("2026-09-07", starts(90).last())
    }

    @Test
    fun `R5 - whole-week average and change from rounded averages`() {
        // Last week (30 Nov to 6 Dec) averages 82.86 -> 82.9, using 1 Dec from before the 7-day range; this week 82.44.
        val weighIns = listOf(weighIn(8, 82.82), weighIn(4, 82.9), weighIn(1, 82.38), weighIn(0, 82.5))
        val (current, previous) = build(weighIns, days = 7)
        assertEquals(82.4, current.averageKg)
        assertEquals(-0.5, current.changeKg)
        assertEquals(82.9, previous.averageKg)
        assertNull(previous.changeKg)
    }

    @Test
    fun `R5 - empty week skipped for comparison`() {
        val weighIns = listOf(weighIn(16, 83.0), weighIn(1, 82.0))
        val (current, empty, older) = build(weighIns)
        assertEquals(-1.0, current.changeKg)
        assertNull(empty.averageKg)
        assertNull(empty.changeKg)
        assertEquals(83.0, older.averageKg)
        assertNull(older.changeKg)
        // The comparison week may lie before the range.
        assertEquals(-1.0, build(weighIns, days = 7).first().changeKg)
    }

    @Test
    fun `R5 - current week in progress`() {
        assertEquals(listOf(true, false), build(emptyList(), days = 7).map { it.inProgress })
        val sunday = LocalDate.of(2026, 12, 13)
        val weeks = build(listOf(weighIn(0, 81.0, sunday)), days = 7, on = sunday)
        assertEquals(LocalDate.of(2026, 12, 7), weeks.single { it.inProgress }.weekStart)
        assertEquals(81.0, weeks.first().averageKg)
    }

    @Test
    fun `R5 - today and weeks in server zone`() =
        runBlocking {
            // 00:30 on Wednesday 9 December in Amsterdam, still Tuesday in UTC.
            val clock = Clock.fixed(Instant.parse("2026-12-08T23:30:00Z"), ZoneId.of("UTC"))
            val repo = ExposedWeightRepository(DatabaseFactory.connect(tempDbPath()))
            val history = WeightService(repo, clock, ZoneId.of("Europe/Amsterdam")).history(7)
            assertEquals(LocalDate.of(2026, 12, 7), history.weeks.single { it.inProgress }.weekStart)
            assertEquals(LocalDate.of(2026, 12, 23), history.days.last().date)
        }
}
