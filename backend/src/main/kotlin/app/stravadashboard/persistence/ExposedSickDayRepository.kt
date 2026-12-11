package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.SickDayRepository
import app.stravadashboard.domain.rings.SickAnswer
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.between
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import java.time.LocalDate

/** Dates as ISO strings, answers as the enum name; a row with any other answer text is skipped. */
class ExposedSickDayRepository(
    private val database: Database,
) : SickDayRepository {
    override suspend fun findBetween(
        from: LocalDate,
        to: LocalDate,
    ): Map<LocalDate, SickAnswer> =
        database.query {
            SickDaysTable
                .selectAll()
                .where { SickDaysTable.date.between(from.toString(), to.toString()) }
                .mapNotNull { row ->
                    SickAnswer.entries
                        .firstOrNull { it.name == row[SickDaysTable.answer] }
                        ?.let { LocalDate.parse(row[SickDaysTable.date]) to it }
                }.toMap()
        }

    override suspend fun insertIfAbsent(
        date: LocalDate,
        answer: SickAnswer,
    ): Boolean =
        database.query {
            SickDaysTable
                .insertIgnore {
                    it[SickDaysTable.date] = date.toString()
                    it[SickDaysTable.answer] = answer.name
                }.insertedCount == 1
        }

    override suspend fun pruneBefore(date: LocalDate) {
        database.query { SickDaysTable.deleteWhere { SickDaysTable.date less date.toString() } }
    }
}
