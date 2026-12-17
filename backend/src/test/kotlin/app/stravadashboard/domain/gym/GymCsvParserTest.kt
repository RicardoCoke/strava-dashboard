package app.stravadashboard.domain.gym

import app.stravadashboard.domain.trainingplan.SemicolonCsv
import app.stravadashboard.testsupport.gymRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

// Workout A is the user's sample export; every other row here is invented.
class GymCsvParserTest {
    private fun parse(
        text: String,
        file: String = "x.csv",
    ): GymParseResult = GymCsvParser.parse(file, SemicolonCsv.parse(text, separator = ','))

    private fun sheet(text: String): GymSheet = assertIs<GymParseResult.Valid>(parse(text)).sheet

    private fun sample(): GymSheet =
        assertIs<GymParseResult.Valid>(GymCsvParser.parse("Workout A.csv", gymRows("workout-a.csv"))).sheet

    @Test
    fun `R3 - parses the Workout A export`() {
        val sheet = sample()
        assertEquals("Workout A", sheet.title)
        assertEquals("Heavy + vertical · ~45 min", sheet.subtitle)
        assertEquals(11, sheet.rows.size)
        assertEquals(
            listOf("Warm-up" to 3, "Plyos" to 3, "Strength" to 3, "Calves" to 2),
            sheet.rows
                .groupingBy { it.block }
                .eachCount()
                .toList(),
        )
        assertEquals("Easy, open up range of motion", sheet.rows.first().cue)
    }

    @Test
    fun `R3 - title and subtitle split at a spaced dash`() {
        val header = "\nBlock,Exercise,Sets × reps\nStrength,Squat,3 × 5\n"
        assertEquals("Workout B" to "Light + horizontal", sheet("Workout B - Light + horizontal$header").titles())
        assertEquals("At home" to null, sheet("At home,,$header").titles())
        assertEquals("Warm-up drills" to null, sheet("Warm-up drills$header").titles())
    }

    @Test
    fun `R3 - no title row uses the file name`() {
        val result = parse("Block,Exercise,Sets × reps\nStrength,Squat,3 × 5", file = "Workout C.CSV")
        assertEquals("Workout C" to null, assertIs<GymParseResult.Valid>(result).sheet.titles())
    }

    @Test
    fun `R3 - header found by name in any column order`() {
        val row = sheet("Notes,sets x reps,Load, EXERCISE ,Rest,Block\nCue,3 × 5,20 kg,Squat,2 min,Strength").rows
        assertEquals(listOf(GymRow("Strength", "Squat", "3 × 5", "20 kg", "2 min", "Cue")), row)
        assertEquals("3 × 5", sheet("Block,Exercise,Sets×reps\nStrength,Squat,3 × 5").rows.single().prescription)
    }

    @Test
    fun `R3 - missing optional columns give null`() {
        val rows = sheet("Block,Exercise,Sets × reps\nStrength,Squat,3 × 5").rows
        assertEquals(listOf(GymRow("Strength", "Squat", "3 × 5", null, null, null)), rows)
    }

    @Test
    fun `R3 - dashes and blanks become null, other text kept`() {
        val rows = sample().rows
        val swings = rows.first { it.name == "Leg swings + walking lunges" }
        assertNull(swings.rest)
        assertNull(swings.load)
        assertNull(rows.first { it.name == "Back squat (or goblet)" }.load)
        assertEquals("Walk back", rows.first { it.name == "A-skips" }.rest)
        assertEquals("RPE 7–8", rows.first { it.name == "Back squat (or goblet)" }.cue)
        assertEquals("90% 1RM", rows.first { it.name.startsWith("Standing calf") }.load)
        assertNull(sheet("Block,Exercise,Sets × reps,Rest\nStrength,Squat,—, - ").rows.single().prescription)
    }

    @Test
    fun `R3 - blank rows skipped, blank block inherits`() {
        val rows = sheet("Title,,\n\nBlock,Exercise,Sets × reps\nStrength,Squat,3 × 5\n,,\n,Lunge,2 × 8\n").rows
        assertEquals(listOf("Squat" to "Strength", "Lunge" to "Strength"), rows.map { it.name to it.block })
    }

    @Test
    fun `R3 - first row without block is invalid`() {
        assertEquals(
            GymParseResult.Invalid("x.csv: row 3 has no Block"),
            parse("Title\nBlock,Exercise,Sets × reps\n,Secret squat,3 × 5"),
        )
    }

    @Test
    fun `R3 - no header or no exercises is invalid without cell values`() {
        val noHeader = parse("Block;Exercise;Sets × reps\nStrength;Secret squat;3 × 5")
        assertEquals(GymParseResult.Invalid("x.csv: no header row with Block, Exercise and Sets × reps"), noHeader)
        assertFalse("Secret" in noHeader.toString())
        val noExercises = parse("Secret title\nBlock,Exercise,Sets × reps\n,,\n")
        assertEquals(GymParseResult.Invalid("x.csv: no exercises"), noExercises)
    }

    private fun GymSheet.titles(): Pair<String, String?> = title to subtitle
}
