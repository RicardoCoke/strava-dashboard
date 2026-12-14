package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.between
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.deleteAll
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert
import java.time.Instant
import java.time.LocalDate

/** Dates are stored as ISO strings, which sort and compare in date order. */
class ExposedWeightRepository(
    private val database: Database,
) : WeightRepository {
    override suspend fun findBetween(
        from: LocalDate,
        to: LocalDate,
    ): List<WeighIn> =
        database.query {
            WeightDaysTable
                .selectAll()
                .where { WeightDaysTable.date.between(from.toString(), to.toString()) }
                .orderBy(WeightDaysTable.date, SortOrder.ASC)
                .map { WeighIn(LocalDate.parse(it[WeightDaysTable.date]), Kg(it[WeightDaysTable.weightKg])) }
        }

    override suspend fun replaceRange(
        from: LocalDate,
        to: LocalDate,
        weighIns: List<WeighIn>,
        fetchedAt: Instant,
    ) {
        database.query {
            WeightDaysTable.deleteWhere { date.between(from.toString(), to.toString()) }
            WeightDaysTable.batchInsert(weighIns) { weighIn ->
                this[WeightDaysTable.date] = weighIn.date.toString()
                this[WeightDaysTable.weightKg] = weighIn.weight.value
                this[WeightDaysTable.fetchedAt] = fetchedAt.epochSecond
            }
        }
    }

    override suspend fun pruneBefore(date: LocalDate) {
        database.query { WeightDaysTable.deleteWhere { WeightDaysTable.date less date.toString() } }
    }

    override suspend fun clear() {
        database.query {
            WeightDaysTable.deleteAll()
            WeightStateTable.deleteAll()
        }
    }

    override suspend fun lastSuccessAt(): Instant? =
        database.query {
            WeightStateTable
                .selectAll()
                .limit(1)
                .firstOrNull()
                ?.get(WeightStateTable.lastSuccessAt)
                ?.let(Instant::ofEpochSecond)
        }

    override suspend fun saveLastSuccessAt(at: Instant) {
        database.query {
            WeightStateTable.upsert {
                it[id] = SINGLE_ROW_ID
                it[lastSuccessAt] = at.epochSecond
            }
        }
    }

    private companion object {
        const val SINGLE_ROW_ID = 1
    }
}
