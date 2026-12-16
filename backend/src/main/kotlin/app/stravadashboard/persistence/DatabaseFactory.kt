package app.stravadashboard.persistence

import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.DatabaseConfig
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.statements.StatementType
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import java.sql.Connection
import kotlin.io.path.Path
import kotlin.io.path.createDirectories

object DatabaseFactory {
    /** Opens (or creates) the SQLite file at [dbPath], creates missing tables and adds columns added since. */
    fun connect(dbPath: String): Database {
        Path(dbPath).toAbsolutePath().parent?.createDirectories()
        val database =
            Database.connect(
                url = "jdbc:sqlite:$dbPath",
                driver = "org.sqlite.JDBC",
                setupConnection = ::setUp,
                databaseConfig = DatabaseConfig { defaultIsolationLevel = Connection.TRANSACTION_SERIALIZABLE },
            )
        transaction(database) {
            SchemaUtils.create(
                RunsTable,
                RunLapsTable,
                RunSplitsTable,
                RunStreamPacesTable,
                RunHrHistogramsTable,
                RunHrDriftsTable,
                SyncStateTable,
                WellnessDaysTable,
                WellnessStateTable,
                RingDaysTable,
                SickDaysTable,
                WeightDaysTable,
                WeightStateTable,
                WithingsLinkTable,
            )
            addColumnIfMissing(SyncStateTable.tableName, SyncStateTable.historyStart.name, "INTEGER")
            addColumnIfMissing(SyncStateTable.tableName, SyncStateTable.lastAttemptAt.name, "INTEGER")
            addColumnIfMissing(RunsTable.tableName, RunsTable.movingTimeS.name, "INTEGER")
            addColumnIfMissing(RunLapsTable.tableName, RunLapsTable.averageHeartrate.name, "REAL")
            addColumnIfMissing(RunsTable.tableName, RunsTable.splitsSaved.name, "BOOLEAN")
            addColumnIfMissing(WellnessStateTable.tableName, WellnessStateTable.historyDays.name, "INTEGER")
            refetchGarminRunsOnce()
        }
        return database
    }

    private fun setUp(connection: Connection) {
        connection.createStatement().use {
            it.execute("PRAGMA foreign_keys = ON")
            // WAL: page reads don't wait on a sync's writes. Kept in the file, so a no-op after the first.
            it.execute("PRAGMA journal_mode = WAL")
        }
    }

    /** `CREATE TABLE IF NOT EXISTS` doesn't add columns to an existing table, so files from before need this. */
    private fun Transaction.addColumnIfMissing(
        table: String,
        column: String,
        sqlType: String,
    ) {
        val existing = mutableListOf<String>()
        exec("PRAGMA table_info($table)") { rows -> while (rows.next()) existing += rows.getString("name") }
        if (column !in existing) exec("ALTER TABLE $table ADD COLUMN $column $sqlType")
    }

    /**
     * Before 2026-12-15 splits from Garmin files counted pauses as running time, and some run types were left out.
     * This makes the next syncs list all Garmin activities and fetch those splits again, once. Splits from Strava
     * can't be fetched any more; they are the ones with a grade-adjusted speed.
     */
    private fun Transaction.refetchGarminRunsOnce() {
        var version = 0
        exec("PRAGMA user_version") { rows -> if (rows.next()) version = rows.getInt(1) }
        if (version > 0) return
        exec(
            "UPDATE runs SET splits_saved = NULL WHERE start_date_local >= '2026-11-10' AND trainer = 0 " +
                "AND average_heartrate IS NOT NULL " +
                "AND id NOT IN (SELECT run_id FROM run_splits WHERE grade_adjusted_speed_mps IS NOT NULL)",
        )
        exec("UPDATE sync_state SET history_start = NULL")
        exec("PRAGMA user_version = 1", explicitStatementType = StatementType.OTHER)
    }
}

internal suspend fun <T> Database.query(block: suspend Transaction.() -> T): T =
    newSuspendedTransaction(Dispatchers.IO, this) { block() }
