package app.stravadashboard.domain.ports

import app.stravadashboard.domain.weight.WeighIn
import java.time.Instant
import java.time.LocalDate

/** The local weigh-in cache (feature 032): one row per day plus when the last fetch succeeded. */
interface WeightRepository {
    /** Weigh-ins from [from] to [to] inclusive, in ascending order. */
    suspend fun findBetween(
        from: LocalDate,
        to: LocalDate,
    ): List<WeighIn>

    /** Replaces every stored weigh-in from [from] to [to] inclusive with [weighIns], in one transaction. */
    suspend fun replaceRange(
        from: LocalDate,
        to: LocalDate,
        weighIns: List<WeighIn>,
        fetchedAt: Instant,
    )

    suspend fun pruneBefore(date: LocalDate)

    /** Deletes every weigh-in and the last success, in one transaction (feature 033: a source switch). */
    suspend fun clear()

    suspend fun lastSuccessAt(): Instant?

    suspend fun saveLastSuccessAt(at: Instant)
}
