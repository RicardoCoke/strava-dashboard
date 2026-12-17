package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.GymFile
import app.stravadashboard.domain.ports.GymFiles
import app.stravadashboard.domain.ports.GymWorkoutSource
import app.stravadashboard.domain.ports.MAX_PLAN_FILE_BYTES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/** Reads every `*.csv` in the gym folder [dir] on each call, with no cache (feature 036). */
class GymWorkoutFileSource(
    private val dir: String?,
) : GymWorkoutSource {
    private val log = LoggerFactory.getLogger(GymWorkoutFileSource::class.java)

    override suspend fun read(): GymFiles {
        val configured = dir ?: return GymFiles.NotConfigured
        return withContext(Dispatchers.IO) {
            try {
                readFolder(Path.of(configured))
            } catch (e: IOException) {
                unreadable(e)
            } catch (e: InvalidPathException) {
                unreadable(e)
            } catch (e: UncheckedIOException) {
                // Files.list reads the folder lazily: an I/O error mid-listing comes out unchecked.
                unreadable(e)
            }
        }
    }

    /** In name order, so the file reported as too large is the same one every time (as for parse errors). */
    private fun readFolder(folder: Path): GymFiles {
        val csvFiles =
            Files.list(folder).use { paths -> paths.filter(::isCsvFile).toList() }.sortedBy {
                it.fileName.toString().lowercase()
            }
        val tooLarge = csvFiles.firstOrNull { Files.size(it) > MAX_PLAN_FILE_BYTES }
        return if (tooLarge != null) {
            GymFiles.TooLarge(tooLarge.fileName.toString())
        } else {
            GymFiles.Content(csvFiles.map { GymFile(it.fileName.toString(), decodeText(Files.readAllBytes(it))) })
        }
    }

    /** Hidden files (".x.csv", macOS "._x.csv") and folders are skipped; the extension may be any case. */
    private fun isCsvFile(path: Path): Boolean {
        val name = path.fileName.toString()
        return !name.startsWith(".") && name.endsWith(".csv", ignoreCase = true) && Files.isRegularFile(path)
    }

    private fun unreadable(e: Exception): GymFiles {
        // Class name only: the message would contain the path.
        log.warn("Gym workout files could not be read: {}", e.javaClass.simpleName)
        return GymFiles.Unreadable
    }
}
