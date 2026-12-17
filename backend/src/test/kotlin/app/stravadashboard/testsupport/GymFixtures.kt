package app.stravadashboard.testsupport

import app.stravadashboard.domain.ports.GymFiles
import app.stravadashboard.domain.ports.GymWorkoutSource
import app.stravadashboard.domain.trainingplan.SemicolonCsv
import app.stravadashboard.persistence.decodeText

/**
 * A gym CSV from `src/test/resources/gym`, decoded as the file source does. `workout-a.csv` is the user's own export
 * of Workout A (no names, HR or location); `workout-b.csv` and `at-home.csv` are invented.
 */
fun gymFixture(name: String): String =
    decodeText(requireNotNull(object {}.javaClass.getResource("/gym/$name")).readBytes())

fun gymRows(name: String): List<List<String>> = SemicolonCsv.parse(gymFixture(name), separator = ',')

class FakeGymSource(
    private val files: GymFiles,
) : GymWorkoutSource {
    override suspend fun read(): GymFiles = files
}
