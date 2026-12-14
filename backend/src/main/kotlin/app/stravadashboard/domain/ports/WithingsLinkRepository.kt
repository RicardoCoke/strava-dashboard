package app.stravadashboard.domain.ports

import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens

/** The stored Withings link (feature 033): one row per person's database. */
interface WithingsLinkRepository {
    /** Null when Withings was never connected. */
    suspend fun get(): WithingsLink?

    suspend fun save(tokens: WithingsTokens)

    /** Deletes the tokens and keeps the row, so Withings stays the source. */
    suspend fun disconnect()
}
