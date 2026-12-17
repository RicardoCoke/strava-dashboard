package app.stravadashboard.domain.ports

/** One CSV file from the gym folder (feature 036): its file name and decoded text. */
data class GymFile(
    val name: String,
    val text: String,
)

sealed interface GymFiles {
    data object NotConfigured : GymFiles

    data object Unreadable : GymFiles

    data class TooLarge(
        val fileName: String,
    ) : GymFiles

    data class Content(
        val files: List<GymFile>,
    ) : GymFiles
}

/** Reads one person's folder of gym CSV files. Implementations never log the folder path or file contents. */
interface GymWorkoutSource {
    suspend fun read(): GymFiles
}
