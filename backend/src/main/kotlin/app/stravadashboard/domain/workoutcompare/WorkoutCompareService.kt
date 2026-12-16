package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.config.LthrSetting
import app.stravadashboard.domain.CallBudget
import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.RunClassifier
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.RunType
import app.stravadashboard.domain.ports.ActivitySource
import app.stravadashboard.domain.ports.RunRepository
import app.stravadashboard.domain.ports.SourceResult
import app.stravadashboard.domain.ports.SyncStateRepository
import java.time.Clock
import java.time.LocalDate

/** A run's streams, or why the comparison falls back to per-km splits. */
private sealed interface Fetch {
    data class Got(
        val stream: RunStream,
    ) : Fetch

    data class Fallback(
        val coarse: Coarse,
    ) : Fetch
}

private fun failure(result: SourceResult<*>): Fetch =
    Fetch.Fallback(
        if (result is SourceResult.RateLimited) {
            Coarse(CoarseReason.RATE_LIMITED, retryAfter = result.until)
        } else {
            Coarse(CoarseReason.GARMIN_UNAVAILABLE)
        },
    )

private fun CompareFilter.matches(type: RunType): Boolean =
    when (this) {
        CompareFilter.ALL -> true
        CompareFilter.WORKOUTS -> type is RunType.Workout
        CompareFilter.LONG -> type == RunType.LongRun
        CompareFilter.EASY -> type == RunType.Easy
    }

/**
 * Feature 025. Reads the person's store; per-second data comes from [source] on demand, charged to the [budget] the
 * sync uses, and is never stored. [source] is null when the person has no Garmin key.
 */
@Suppress("LongParameterList")
class WorkoutCompareService(
    private val runs: RunRepository,
    private val source: ActivitySource?,
    private val budget: CallBudget,
    private val syncState: SyncStateRepository,
    private val activitiesFrom: LocalDate,
    private val lthr: LthrSetting,
    private val clock: Clock,
) {
    suspend fun list(filter: CompareFilter): List<RunActivity> =
        runs
            .findAll()
            .filter { it.isRun && filter.matches(RunClassifier.classify(it)) }
            .sortedWith(compareByDescending<RunActivity> { it.startUtc }.thenByDescending { it.id.value })
            .take(LIST_SIZE)

    suspend fun compare(
        a: ActivityId,
        b: ActivityId,
    ): CompareOutcome {
        val stored = runs.findAll().filter { it.isRun }.associateBy { it.id }
        val first = stored[a]
        val second = stored[b]
        return if (first == null || second == null) {
            CompareOutcome.RunNotFound
        } else {
            val (earlier, later) =
                listOf(first, second).sortedWith(compareBy<RunActivity> { it.startUtc }.thenBy { it.id.value })
            CompareOutcome.Found(comparison(earlier, later))
        }
    }

    private suspend fun comparison(
        earlier: RunActivity,
        later: RunActivity,
    ): WorkoutComparison {
        val fetched = upFront(earlier, later)?.let { listOf(Fetch.Fallback(it)) } ?: fetchEach(listOf(earlier, later))
        val streams = fetched.filterIsInstance<Fetch.Got>().map { it.stream }.takeIf { it.size == 2 }
        val coarse = fetched.filterIsInstance<Fetch.Fallback>().firstOrNull()?.coarse
        val zones = (lthr as? LthrSetting.Valid)?.let { HeartRateZones(it.lthr) }
        val a = ComparedRun(earlier, streams?.get(0))
        val b = ComparedRun(later, streams?.get(1))
        return WorkoutComparison(
            resolution = if (streams != null) Resolution.STREAM else Resolution.SPLITS,
            coarse = coarse,
            zones = zones,
            earlier = side(a, zones),
            later = side(b, zones),
            intervals = IntervalLayout.of(a, b),
            table = RepComparer.compare(a, b),
        )
    }

    private fun side(
        compared: ComparedRun,
        zones: HeartRateZones?,
    ): CompareSide =
        CompareSide(
            run = compared.run,
            stats = CompareCalculator.stats(compared.run, compared.stream?.drift),
            chart = compared.stream?.let(::streamChart) ?: splitChart(compared.run),
            zoneTime = CompareCalculator.zoneTime(compared.run, zones),
        )

    private fun streamChart(stream: RunStream): ChartData =
        ChartData(CompareCalculator.streamPoints(stream), CompareCalculator.streamLaps(stream))

    private fun splitChart(run: RunActivity): ChartData {
        val points = CompareCalculator.splitPoints(run.splits)
        return ChartData(points, CompareCalculator.storedLaps(run.laps, points))
    }

    /** The first reason, found before any Garmin call, why per-second data can't be fetched. */
    private suspend fun upFront(
        earlier: RunActivity,
        later: RunActivity,
    ): Coarse? {
        val limitedUntil = syncState.get().rateLimitedUntil?.takeIf { it.isAfter(clock.instant()) }
        val beforeGarmin = listOf(earlier, later).firstOrNull { it.localDate.isBefore(activitiesFrom) }
        return when {
            source == null -> Coarse(CoarseReason.NOT_CONFIGURED)
            beforeGarmin != null -> Coarse(CoarseReason.BEFORE_GARMIN, beforeGarmin.id)
            else -> limitedUntil?.let { Coarse(CoarseReason.RATE_LIMITED, retryAfter = it) }
        }
    }

    /** One fetch per run, earlier first; the first fallback stops further calls. */
    private suspend fun fetchEach(pair: List<RunActivity>): List<Fetch> {
        val garmin = requireNotNull(source) { "upFront reports a missing source" }
        val fetched = mutableListOf<Fetch>()
        for (run in pair) {
            fetched += fetch(garmin, run)
            if (fetched.last() is Fetch.Fallback) break
        }
        return fetched
    }

    /** Takes one budget unit first; none left in this window is a fallback too. */
    private suspend fun fetch(
        garmin: ActivitySource,
        run: RunActivity,
    ): Fetch =
        if (!budget.tryConsume()) {
            callLimit()
        } else {
            when (val stream = garmin.runStream(run.id)) {
                is SourceResult.Success -> Fetch.Got(stream.value)
                SourceResult.NotFound -> Fetch.Fallback(Coarse(CoarseReason.NO_DETAIL_FILE, run.id))
                else -> failure(stream)
            }
        }

    private fun callLimit(): Fetch = Fetch.Fallback(Coarse(CoarseReason.CALL_LIMIT, retryAfter = budget.windowEnd()))

    companion object {
        const val LIST_SIZE = 30
    }
}
