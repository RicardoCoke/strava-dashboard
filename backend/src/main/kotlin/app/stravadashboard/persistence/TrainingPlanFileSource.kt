package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.MAX_PLAN_FILE_BYTES
import app.stravadashboard.domain.ports.PlanFile
import app.stravadashboard.domain.ports.TrainingPlanSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/** Reads the plan CSV from [path] on every call: UTF-8 (BOM allowed), falling back to Windows-1252. */
class TrainingPlanFileSource(
    private val path: String?,
) : TrainingPlanSource {
    private val log = LoggerFactory.getLogger(TrainingPlanFileSource::class.java)

    override suspend fun read(): PlanFile {
        val configured = path ?: return PlanFile.NotConfigured
        return withContext(Dispatchers.IO) {
            try {
                val file = Path.of(configured)
                if (Files.size(file) > MAX_PLAN_FILE_BYTES) {
                    PlanFile.TooLarge
                } else {
                    PlanFile.Content(decodeText(Files.readAllBytes(file)))
                }
            } catch (e: IOException) {
                unreadable(e)
            } catch (e: InvalidPathException) {
                unreadable(e)
            }
        }
    }

    private fun unreadable(e: Exception): PlanFile {
        // Class name only: the message would contain the path.
        log.warn("Training plan file could not be read (TRAINING_PLAN_CSV): {}", e.javaClass.simpleName)
        return PlanFile.Unreadable
    }
}
