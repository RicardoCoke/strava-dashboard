package app.stravadashboard.domain.gym

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WorkingSetsTest {
    @Test
    fun `R4 - leading number before times sign is the set count`() {
        val cases =
            mapOf(
                "3 × 5" to 3,
                "3 × 8/leg" to 3,
                "2 × 8/leg" to 2,
                "5 × 4 reps × 4 s hold" to 5,
                "2 × 20 m" to 2,
                "3x12" to 3,
                "3 X 12" to 3,
            )
        cases.forEach { (prescription, sets) -> assertEquals(sets, WorkingSets.count(prescription), prescription) }
    }

    @Test
    fun `R4 - no leading count gives null`() {
        assertNull(WorkingSets.count("10/leg each"))
        assertNull(WorkingSets.count("AMRAP"))
        assertNull(WorkingSets.count(null))
    }
}
