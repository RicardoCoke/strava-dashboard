package app.stravadashboard.persistence

import app.stravadashboard.testsupport.NOW
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.weighIn
import kotlinx.coroutines.runBlocking
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

// All weights here are invented.
class ExposedWeightRepositoryTest {
    @Test
    fun `R2 - weight tables created on an existing file without changing others`() =
        runBlocking {
            val path = tempDbPath()
            DatabaseFactory.connect(path)
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                it.createStatement().execute("DROP TABLE weight_days")
                it.createStatement().execute("DROP TABLE weight_state")
                it.createStatement().execute("INSERT INTO sick_days (date, answer) VALUES ('2026-12-01', 'yes')")
            }

            val repo = ExposedWeightRepository(DatabaseFactory.connect(path))
            repo.replaceRange(WEIGHT_TODAY, WEIGHT_TODAY, listOf(weighIn(0, 82.0)), NOW)
            repo.saveLastSuccessAt(NOW)

            assertEquals(listOf(weighIn(0, 82.0)), repo.findBetween(WEIGHT_TODAY, WEIGHT_TODAY))
            assertEquals(NOW, repo.lastSuccessAt())
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                val rows = it.createStatement().executeQuery("SELECT COUNT(*) FROM sick_days")
                assertEquals(1, rows.getInt(1))
            }
        }
}
