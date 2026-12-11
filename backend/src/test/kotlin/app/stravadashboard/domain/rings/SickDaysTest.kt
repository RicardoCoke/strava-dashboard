package app.stravadashboard.domain.rings

import app.stravadashboard.testsupport.wellnessDay
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All data here is invented.
class SickDaysTest {
    private val today = LocalDate.of(2026, 12, 11)

    private fun daysBack(n: Long) = today.minusDays(n)

    @Test
    fun `R1 - flags at inclusive thresholds`() {
        assertTrue(SickDays.matches(39, 55.0, 50.0, 51.0, 60.0))
    }

    @Test
    fun `R1 - each threshold just missed is not flagged`() {
        assertFalse(SickDays.matches(40, 55.0, 50.0, 51.0, 60.0))
        assertFalse(SickDays.matches(39, 55.0, 50.1, 51.0, 60.0))
        assertFalse(SickDays.matches(39, 55.0, 50.0, 51.1, 60.0))
    }

    /** D−3..D−1 at resting HR 50 / HRV 60, then D at [rhr] / [hrv], no sleep anywhere. */
    private fun calculator(
        rhr: Int?,
        hrv: Double?,
        baselineDays: Iterable<Long> = 1L..3L,
    ): RingsCalculator {
        val wellness = baselineDays.map { wellnessDay(daysBack(it), 50, 60.0) } + wellnessDay(today, rhr, hrv)
        return RingsCalculator(wellness, emptyMap())
    }

    @Test
    fun `R1 - stored days that look sick are flagged`() {
        val calc = calculator(55, 51.0)
        // HRV component 12.5 and resting HR component 0, reweighted without sleep: 8.8.
        assertEquals(8.8, requireNotNull(calc.recovery(today)), 0.05)
        assertTrue(calc.looksSick(today))
    }

    @Test
    fun `R1 - missing resting HR, HRV, baseline or recovery is never flagged`() {
        assertFalse(calculator(null, 51.0).looksSick(today))
        assertFalse(calculator(55, null).looksSick(today))
        assertFalse(calculator(55, 51.0, baselineDays = 1L..2L).looksSick(today))
    }

    @Test
    fun `R1 - uses the 30-day baseline not the 7-day one`() {
        assertTrue(calculator(55, 51.0, baselineDays = 10L..20L step 5).looksSick(today))
        assertFalse(calculator(55, 51.0, baselineDays = 31L..33L).looksSick(today))
    }

    @Test
    fun `R3 - sick mark from answer and flag`() {
        assertEquals(SickMark.CONFIRMED, SickDays.mark(false, SickAnswer.YES))
        assertNull(SickDays.mark(true, SickAnswer.NO))
        assertEquals(SickMark.POSSIBLE, SickDays.mark(true, SickAnswer.DISMISSED))
        assertEquals(SickMark.POSSIBLE, SickDays.mark(true, null))
        assertNull(SickDays.mark(false, SickAnswer.DISMISSED))
        assertNull(SickDays.mark(false, null))
    }

    @Test
    fun `R3 - asks about the latest flagged day in the last 3 days only if unanswered`() {
        fun prompt(
            flagged: Set<Long>,
            answers: Map<Long, SickAnswer> = emptyMap(),
        ) = SickDays.promptDate(
            today,
            { it in flagged.map(::daysBack) },
            answers.mapKeys { daysBack(it.key) },
        )
        assertEquals(daysBack(1), prompt(setOf(1, 3)))
        assertNull(prompt(setOf(3)))
        assertNull(prompt(setOf(0, 1), mapOf(0L to SickAnswer.NO)))
        assertEquals(daysBack(2), prompt(setOf(2)))
        assertNull(prompt(setOf(0), mapOf(0L to SickAnswer.DISMISSED)))
    }

    @Test
    fun `R4 - yes covers the run of flagged days before it`() {
        val flagged = setOf(0L, 1L, 2L, 4L).map(::daysBack)
        assertEquals(
            listOf(daysBack(1), daysBack(2)),
            SickDays.runBefore(today, daysBack(89), { it in flagged }, emptyMap()),
        )
        // An answered day ends the run, and so does the earliest graph day.
        assertEquals(
            listOf(daysBack(1)),
            SickDays.runBefore(today, daysBack(89), { it in flagged }, mapOf(daysBack(2) to SickAnswer.NO)),
        )
        assertEquals(listOf(daysBack(1)), SickDays.runBefore(today, daysBack(1), { it in flagged }, emptyMap()))
    }
}
