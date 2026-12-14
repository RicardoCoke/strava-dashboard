package app.stravadashboard.garmin

import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import org.slf4j.LoggerFactory
import java.time.LocalDate

/** Weigh-ins (feature 032): the first valid one of each Garmin local date, in kg. Weights are never logged. */
class GarminWeightSource(
    private val garmin: GarminConnect,
) : WeightSource {
    /** Ranges longer than [MAX_RANGE_DAYS] go in several calls, oldest first, stopping at the first failure. */
    override suspend fun fetch(
        oldest: LocalDate,
        newest: LocalDate,
    ): WeightFetchResult {
        val weighIns = mutableListOf<WeighIn>()
        var summaries = 0
        var from = oldest
        while (from <= newest) {
            val to = minOf(newest, from.plusDays(MAX_RANGE_DAYS - 1))
            val call =
                garmin.getJson(
                    "weight",
                    { it.body<GarminWeightRangeDto>() },
                    empty = GarminWeightRangeDto(emptyList()),
                ) {
                    url("${GarminConnect.BASE_URL}$WEIGHT_PATH/$from/$to")
                    parameter("includeAll", "true")
                }
            if (call !is GarminCall.Ok) return WeightFetchResult.Failed(call.toWellness())
            summaries += call.value.dailyWeightSummaries.size
            // Only the chunk's own dates, so an out-of-range day from Garmin can't be stored twice.
            weighIns += firstWeighIns(call.value).filter { it.date in from..to }
            from = to.plusDays(1)
        }
        log.info("Garmin Connect returned {} weight days ({} with a weigh-in)", summaries, weighIns.size)
        return WeightFetchResult.Ok(weighIns)
    }

    internal companion object {
        private const val MAX_RANGE_DAYS = 91L
        private const val WEIGHT_PATH = "/weight-service/weight/range"
        private const val GRAMS_PER_KG = 1000.0
        private val log = LoggerFactory.getLogger(GarminWeightSource::class.java)

        /**
         * Per summary, the valid weight with the earliest time (untimed ones last, ties in list order), falling back to
         * `latestWeight` when there is no metric list. A summary with a missing or non-ISO date, or no valid weight, is
         * skipped.
         */
        fun firstWeighIns(dto: GarminWeightRangeDto): List<WeighIn> =
            dto.dailyWeightSummaries.mapNotNull { summary ->
                val date = summary.summaryDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val metrics = summary.allWeightMetrics.orEmpty().ifEmpty { listOfNotNull(summary.latestWeight) }
                val first =
                    metrics
                        .filter { (it.weight ?: 0.0) > 0 }
                        .minByOrNull { it.timestampGMT ?: Long.MAX_VALUE }
                        ?.weight
                if (date == null || first == null) null else WeighIn(date, Kg(first / GRAMS_PER_KG))
            }
    }
}
