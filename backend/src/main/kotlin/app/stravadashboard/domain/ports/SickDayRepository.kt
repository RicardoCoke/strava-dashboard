package app.stravadashboard.domain.ports

import app.stravadashboard.domain.rings.SickAnswer
import java.time.LocalDate

/** The "Are you sick?" answers, one per date, never overwritten (feature 026). */
interface SickDayRepository {
    suspend fun findBetween(
        from: LocalDate,
        to: LocalDate,
    ): Map<LocalDate, SickAnswer>

    /** Stores [answer] unless [date] already has one; true when it was stored. */
    suspend fun insertIfAbsent(
        date: LocalDate,
        answer: SickAnswer,
    ): Boolean

    suspend fun pruneBefore(date: LocalDate)
}
