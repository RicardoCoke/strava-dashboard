package app.stravadashboard.domain.gym

import app.stravadashboard.domain.ports.GymFile
import app.stravadashboard.domain.ports.GymFiles
import app.stravadashboard.domain.ports.GymWorkoutSource
import app.stravadashboard.domain.trainingplan.SemicolonCsv
import org.slf4j.LoggerFactory

/** One person's gym workouts, read from their folder of exported tabs on every call (feature 036). */
class GymService(
    private val source: GymWorkoutSource,
) {
    private val log = LoggerFactory.getLogger(GymService::class.java)

    suspend fun get(): GymResult =
        when (val files = source.read()) {
            GymFiles.NotConfigured -> GymResult.Ready(emptyList())
            GymFiles.Unreadable -> GymResult.Unavailable
            is GymFiles.TooLarge -> invalid("${files.fileName} is larger than 1 MB.")
            is GymFiles.Content -> workouts(files.files)
        }

    private fun workouts(files: List<GymFile>): GymResult {
        val sheets = mutableListOf<Pair<String, GymSheet>>()
        for (file in files.sortedBy { it.name.lowercase() }) {
            when (val parsed = GymCsvParser.parse(file.name, SemicolonCsv.parse(file.text, separator = ','))) {
                is GymParseResult.Valid -> sheets += file.name to parsed.sheet
                is GymParseResult.Invalid -> return invalid(parsed.reason)
            }
        }
        val (home, workouts) = sheets.partition { (name, _) -> GymWorkouts.isAtHomeFile(name) }
        return if (home.size > 1) {
            invalid("More than one At home file.")
        } else {
            GymResult.Ready(GymWorkouts.build(workouts.map { it.second }, home.firstOrNull()?.second))
        }
    }

    private fun invalid(reason: String): GymResult {
        log.warn("Gym workout file is invalid: {}", reason)
        return GymResult.Invalid(reason)
    }
}
