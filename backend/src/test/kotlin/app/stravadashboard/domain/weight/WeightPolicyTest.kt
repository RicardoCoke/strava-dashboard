package app.stravadashboard.domain.weight

import app.stravadashboard.testsupport.TEST_ZONE
import app.stravadashboard.testsupport.WEIGHT_TODAY
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WeightPolicyTest {
    private fun range(lastSuccessAt: String?) =
        WeightPolicy.fetchRange(lastSuccessAt?.let(Instant::parse), WEIGHT_TODAY, TEST_ZONE)

    @Test
    fun `R2 - first fetch back-fills 121 days, later from last success minus 6, capped`() {
        assertEquals(LocalDate.of(2026, 8, 11)..WEIGHT_TODAY, range(null))
        assertEquals(LocalDate.of(2026, 12, 2)..WEIGHT_TODAY, range("2026-12-08T07:00:00Z"))
        assertEquals(LocalDate.of(2026, 8, 11)..WEIGHT_TODAY, range("2026-07-01T07:00:00Z"))
    }
}
