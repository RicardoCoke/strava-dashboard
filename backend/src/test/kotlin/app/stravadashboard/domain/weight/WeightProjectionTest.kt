package app.stravadashboard.domain.weight

import app.stravadashboard.domain.model.roundTwoDecimals
import app.stravadashboard.testsupport.WEIGHT_TODAY
import app.stravadashboard.testsupport.weighIn
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// All weights here are invented; the expected numbers are the spec's AC4.3 and AC4.4 examples.
class WeightProjectionTest {
    private val today = WEIGHT_TODAY

    private fun band(vararg weighIns: WeighIn) = WeightProjection.band(weighIns.toList(), today)

    private fun rounded(
        band: Map<LocalDate, ClosedFloatingPointRange<Double>>,
        daysAhead: Long,
    ): Pair<Double, Double> {
        val range = band.getValue(today.plusDays(daysAhead))
        return roundTwoDecimals(range.start) to roundTwoDecimals(range.endInclusive)
    }

    @Test
    fun `R4 - no band with too few or too close weigh-ins`() {
        assertTrue(band(weighIn(14, 83.0), weighIn(7, 82.5), weighIn(0, 82.0)).isEmpty())
        assertTrue(band(weighIn(13, 83.0), weighIn(9, 82.8), weighIn(4, 82.4), weighIn(0, 82.0)).isEmpty())
        assertEquals(15, band(weighIn(14, 83.0), weighIn(9, 82.8), weighIn(4, 82.4), weighIn(0, 82.0)).size)
    }

    @Test
    fun `R4 - band from least squares widens ahead`() {
        val band = band(weighIn(21, 84.0), weighIn(14, 83.0), weighIn(7, 83.5), weighIn(0, 82.5))
        assertEquals((0L..14L).map { today.plusDays(it) }, band.keys.sorted())
        assertEquals(82.03 to 83.27, rounded(band, 0))
        assertEquals(80.94 to 82.76, rounded(band, 14))
    }

    @Test
    fun `R4 - zero scatter uses 0_1 kg floor`() {
        val band = band(weighIn(21, 84.0), weighIn(14, 83.5), weighIn(7, 83.0), weighIn(0, 82.5))
        assertEquals(82.4 to 82.6, rounded(band, 0))
        assertEquals(81.4 to 81.6, rounded(band, 14))
    }

    @Test
    fun `R4 - band same for every range and ignores older weigh-ins`() {
        val recent = listOf(weighIn(21, 84.0), weighIn(14, 83.0), weighIn(7, 83.5), weighIn(0, 82.5))
        val withOlder = recent + weighIn(28, 99.0) + weighIn(40, 70.0)
        assertEquals(WeightProjection.band(recent, today), WeightProjection.band(withOlder, today))
        val bands =
            listOf(7L, 30L, 60L, 90L).map { days ->
                WeightSeries.build(recent, today.minusDays(days - 1), today).filter { it.date >= today }
            }
        bands.forEach { assertEquals(bands.first(), it) }
    }
}
