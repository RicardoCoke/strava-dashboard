package app.stravadashboard.persistence

import app.stravadashboard.domain.rings.RingDay
import app.stravadashboard.domain.rings.SickAnswer
import app.stravadashboard.testsupport.tempDbPath
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.transactions.transaction
import java.sql.DriverManager
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// All data here is invented.
class ExposedSickDayRepositoryTest {
    private val day = LocalDate.of(2026, 12, 10)

    @Test
    fun `R2 - one answer per date and never overwritten`() =
        runBlocking {
            val repo = ExposedSickDayRepository(DatabaseFactory.connect(tempDbPath()))
            assertTrue(repo.insertIfAbsent(day, SickAnswer.YES))
            assertFalse(repo.insertIfAbsent(day, SickAnswer.NO))
            assertEquals(mapOf(day to SickAnswer.YES), repo.findBetween(day, day))
        }

    @Test
    fun `R2 - sick_days table added without changing existing rows`() =
        runBlocking {
            val path = tempDbPath()
            // A ring_days table from before 026, with one row, and no sick_days table.
            DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
                connection.createStatement().use {
                    it.execute(
                        "CREATE TABLE ring_days (date TEXT PRIMARY KEY, sleep_s INTEGER, strain REAL, " +
                            "fetched_at INTEGER NOT NULL)",
                    )
                    it.execute("INSERT INTO ring_days VALUES ('$day', 27000, 11.5, 1765400000)")
                }
            }
            val database = DatabaseFactory.connect(path)
            assertEquals(mapOf(day to RingDay(27_000, 11.5)), ExposedRingDayRepository(database).findBetween(day, day))
            val sick = ExposedSickDayRepository(database)
            assertTrue(sick.insertIfAbsent(day, SickAnswer.YES))
            assertEquals(mapOf(day to SickAnswer.YES), sick.findBetween(day, day))
        }

    @Test
    fun `R2 - finds answers in range and skips unknown text`() =
        runBlocking {
            val database = DatabaseFactory.connect(tempDbPath())
            val repo = ExposedSickDayRepository(database)
            repo.insertIfAbsent(day.minusDays(1), SickAnswer.NO)
            repo.insertIfAbsent(day, SickAnswer.DISMISSED)
            repo.insertIfAbsent(day.plusDays(1), SickAnswer.YES)
            transaction(database) {
                SickDaysTable.insert {
                    it[date] = day.minusDays(2).toString()
                    it[answer] = "MAYBE"
                }
            }
            assertEquals(
                mapOf(day.minusDays(1) to SickAnswer.NO, day to SickAnswer.DISMISSED),
                repo.findBetween(day.minusDays(2), day),
            )
            repo.pruneBefore(day)
            assertEquals(setOf(day, day.plusDays(1)), repo.findBetween(day.minusDays(9), day.plusDays(9)).keys)
        }
}
