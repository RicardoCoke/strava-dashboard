package app.stravadashboard.domain.rings

import app.stravadashboard.domain.ports.RingDayRepository
import app.stravadashboard.domain.ports.SickDayRepository
import app.stravadashboard.domain.ports.WellnessRepository
import app.stravadashboard.domain.wellness.WellnessDay
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRingDayRepository
import app.stravadashboard.persistence.ExposedSickDayRepository
import app.stravadashboard.persistence.ExposedWellnessRepository
import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.wellnessDay
import kotlinx.coroutines.runBlocking
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RingsServiceTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-10T10:00:00Z"), TEST_ZONE)
    private val today = LocalDate.of(2026, 11, 10)

    @Test
    fun `R5 - reads from first day minus 31`() =
        runBlocking {
            val database = DatabaseFactory.connect(tempDbPath())
            val reads = mutableListOf<Pair<LocalDate, LocalDate>>()
            val wellness =
                object : WellnessRepository by ExposedWellnessRepository(database) {
                    override suspend fun findBetween(
                        from: LocalDate,
                        to: LocalDate,
                    ): List<WellnessDay> = emptyList<WellnessDay>().also { reads += from to to }
                }
            val rings =
                object : RingDayRepository by ExposedRingDayRepository(database) {
                    override suspend fun findBetween(
                        from: LocalDate,
                        to: LocalDate,
                    ): Map<LocalDate, RingDay> = emptyMap<LocalDate, RingDay>().also { reads += from to to }
                }
            val sick =
                object : SickDayRepository by ExposedSickDayRepository(database) {
                    override suspend fun findBetween(
                        from: LocalDate,
                        to: LocalDate,
                    ): Map<LocalDate, SickAnswer> = emptyMap<LocalDate, SickAnswer>().also { reads += from to to }
                }

            val history = RingsService(true, wellness, rings, sick, clock, TEST_ZONE).history(90)

            val first = today.minusDays(89)
            assertEquals(first, history.days.first().date)
            // 026 AC3.6: answers are read for the shown range only.
            assertEquals(listOf(first.minusDays(31) to today, first.minusDays(31) to today, first to today), reads)
        }

    @Test
    fun `R4 - second answer for a day gives not asked`() =
        runBlocking {
            val database = DatabaseFactory.connect(tempDbPath())
            val wellness = ExposedWellnessRepository(database)
            val days = (1L..3L).map { wellnessDay(today.minusDays(it), 50, 60.0) } + wellnessDay(today, 55, 51.0)
            wellness.replaceRange(today.minusDays(3), today, days, clock.instant())
            val service =
                RingsService(
                    true,
                    wellness,
                    ExposedRingDayRepository(database),
                    ExposedSickDayRepository(database),
                    clock,
                    TEST_ZONE,
                )

            assertTrue(service.answerSick(today, SickAnswer.YES))
            assertFalse(service.answerSick(today, SickAnswer.NO))
            val last = service.history(7).days.last()
            assertEquals(SickMark.CONFIRMED, last.sick)
        }
}
