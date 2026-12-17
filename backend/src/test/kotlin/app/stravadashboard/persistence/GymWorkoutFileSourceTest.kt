package app.stravadashboard.persistence

import app.stravadashboard.domain.ports.GymFile
import app.stravadashboard.domain.ports.GymFiles
import app.stravadashboard.domain.ports.MAX_PLAN_FILE_BYTES
import app.stravadashboard.testsupport.captureLogs
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

// All file content here is invented.
class GymWorkoutFileSourceTest {
    private val dir: Path = Files.createTempDirectory("gym-test")

    private fun read(path: String? = dir.toString()): GymFiles = runBlocking { GymWorkoutFileSource(path).read() }

    private fun files(): List<GymFile> = assertIs<GymFiles.Content>(read()).files.sortedBy { it.name }

    @Test
    fun `R2 - no folder is not configured`() {
        assertEquals(GymFiles.NotConfigured, read(null))
    }

    @Test
    fun `R2 - empty folder gives no files`() {
        assertEquals(GymFiles.Content(emptyList()), read())
        Files.writeString(dir.resolve("notes.txt"), "x")
        assertEquals(GymFiles.Content(emptyList()), read())
    }

    @Test
    fun `R2 - reads csv files only, any case, skips hidden files and folders`() {
        Files.writeString(dir.resolve("Leg workouts for running - Workout B.csv"), "b")
        Files.writeString(dir.resolve("Leg workouts for running - Workout A.CSV"), "a")
        Files.writeString(dir.resolve("notes.txt"), "n")
        Files.writeString(dir.resolve(".hidden.csv"), "h")
        Files.createDirectory(dir.resolve("old.csv"))
        assertEquals(
            listOf(
                GymFile("Leg workouts for running - Workout A.CSV", "a"),
                GymFile("Leg workouts for running - Workout B.csv", "b"),
            ),
            files(),
        )
    }

    @Test
    fun `R2 - strips BOM and falls back to windows-1252`() {
        Files.write(
            dir.resolve("a.csv"),
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Block".toByteArray(),
        )
        Files.write(dir.resolve("b.csv"), byteArrayOf('3'.code.toByte(), 0xD7.toByte(), '5'.code.toByte()))
        assertEquals(listOf("Block", "3×5"), files().map { it.text })
    }

    @Test
    fun `R2 - file over 1 MB is too large`() {
        Files.write(dir.resolve("big.csv"), ByteArray(MAX_PLAN_FILE_BYTES.toInt() + 1) { 'a'.code.toByte() })
        assertEquals(GymFiles.TooLarge("big.csv"), read())
    }

    @Test
    fun `R2 - unreadable folder logs class only`() {
        val missing = dir.resolve("secret-folder").toString()
        lateinit var result: GymFiles
        val logs = captureLogs { result = read(missing) }
        assertEquals(GymFiles.Unreadable, result)
        assertEquals("Gym workout files could not be read: NoSuchFileException", logs)
        assertFalse("secret" in logs)
        val file = Files.writeString(dir.resolve("file.csv"), "x")
        assertEquals(GymFiles.Unreadable, read(file.toString()))
    }

    @Test
    fun `R2 - folder is re-read on every call`() {
        Files.writeString(dir.resolve("a.csv"), "first")
        assertEquals(listOf("first"), files().map { it.text })
        Files.writeString(dir.resolve("a.csv"), "second")
        Files.writeString(dir.resolve("b.csv"), "new")
        assertEquals(listOf("second", "new"), files().map { it.text })
    }
}
