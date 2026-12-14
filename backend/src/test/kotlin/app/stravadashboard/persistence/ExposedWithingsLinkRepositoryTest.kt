package app.stravadashboard.persistence

import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.testsupport.NOW
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.tempDbPath
import app.stravadashboard.testsupport.weighIn
import kotlinx.coroutines.runBlocking
import java.sql.DriverManager
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// All tokens and weights here are invented.
class ExposedWithingsLinkRepositoryTest {
    private val tokens =
        WithingsTokens("invented-access-1", "invented-refresh-1", Instant.parse("2026-12-09T13:00:00Z"))

    @Test
    fun `R7 - withings_link created on an existing file without changing others`() =
        runBlocking {
            val path = tempDbPath()
            ExposedWeightRepository(DatabaseFactory.connect(path)).saveLastSuccessAt(NOW)
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                it.createStatement().execute("DROP TABLE withings_link")
            }

            val database = DatabaseFactory.connect(path)
            assertEquals(NOW, ExposedWeightRepository(database).lastSuccessAt())
            assertNull(ExposedWithingsLinkRepository(database).get())
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                val rows = it.createStatement().executeQuery("PRAGMA table_info(withings_link)")
                val columns = buildList { while (rows.next()) add(rows.getString("name") to rows.getString("type")) }
                assertEquals(
                    listOf(
                        "id" to "INT",
                        "access_token" to "TEXT",
                        "refresh_token" to "TEXT",
                        "access_expires_at" to "BIGINT",
                    ),
                    columns,
                )
            }
        }

    @Test
    fun `R7 - save, disconnect nulls tokens, save again`() =
        runBlocking {
            val path = tempDbPath()
            val repo = ExposedWithingsLinkRepository(DatabaseFactory.connect(path))
            assertNull(repo.get())
            repo.save(tokens)
            assertEquals(WithingsLink.Connected(tokens), repo.get())
            repo.disconnect()
            assertEquals(WithingsLink.Disconnected, repo.get())
            DriverManager.getConnection("jdbc:sqlite:$path").use {
                val row =
                    it.createStatement().executeQuery(
                        "SELECT COUNT(*), COUNT(access_token), COUNT(refresh_token), COUNT(access_expires_at) " +
                            "FROM withings_link",
                    )
                assertEquals(listOf(1, 0, 0, 0), (1..4).map(row::getInt))
            }
            repo.save(tokens.copy(accessToken = "invented-access-2"))
            assertEquals(WithingsLink.Connected(tokens.copy(accessToken = "invented-access-2")), repo.get())
        }

    @Test
    fun `R7 - clear deletes weigh-ins and last success`() =
        runBlocking {
            val repo = ExposedWeightRepository(DatabaseFactory.connect(tempDbPath()))
            repo.replaceRange(
                WEIGHT_TODAY.minusDays(130),
                WEIGHT_TODAY,
                listOf(weighIn(125, 90.0), weighIn(0, 82.0)),
                NOW,
            )
            repo.saveLastSuccessAt(NOW)
            repo.clear()
            assertNull(repo.lastSuccessAt())
            assertEquals(emptyList(), repo.findBetween(WEIGHT_TODAY.minusDays(200), WEIGHT_TODAY))
        }
}
