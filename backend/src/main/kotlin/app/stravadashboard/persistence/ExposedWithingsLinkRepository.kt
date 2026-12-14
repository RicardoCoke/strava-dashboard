package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.WithingsLinkRepository
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert
import java.time.Instant

class ExposedWithingsLinkRepository(
    private val database: Database,
) : WithingsLinkRepository {
    override suspend fun get(): WithingsLink? =
        database.query {
            WithingsLinkTable.selectAll().limit(1).firstOrNull()?.let { row ->
                val access = row[WithingsLinkTable.accessToken]
                val refresh = row[WithingsLinkTable.refreshToken]
                val expiresAt = row[WithingsLinkTable.accessExpiresAt]
                if (access == null || refresh == null || expiresAt == null) {
                    WithingsLink.Disconnected
                } else {
                    WithingsLink.Connected(WithingsTokens(access, refresh, Instant.ofEpochSecond(expiresAt)))
                }
            }
        }

    override suspend fun save(tokens: WithingsTokens) = write(tokens)

    override suspend fun disconnect() = write(null)

    private suspend fun write(tokens: WithingsTokens?) {
        database.query {
            WithingsLinkTable.upsert {
                it[id] = SINGLE_ROW_ID
                it[accessToken] = tokens?.accessToken
                it[refreshToken] = tokens?.refreshToken
                it[accessExpiresAt] = tokens?.accessExpiresAt?.epochSecond
            }
        }
    }

    private companion object {
        const val SINGLE_ROW_ID = 1
    }
}
