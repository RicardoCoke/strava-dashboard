package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.RunClassifier
import app.stravadashboard.domain.model.METERS_PER_KM
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.RunType
import app.stravadashboard.domain.model.SECONDS_PER_MINUTE
import app.stravadashboard.domain.trainingload.HrHistogramBuilder
import kotlin.math.ceil

/** One run of a comparison; [stream] is null when both runs are shown from their per-km splits. */
internal class ComparedRun(
    val run: RunActivity,
    val stream: RunStream?,
) {
    val workout: RunType.Workout? = RunClassifier.classify(run) as? RunType.Workout

    /** The reps in the stream; null when this isn't a workout, there is no stream or they aren't found. */
    val repSpans: List<Span>? = stream?.let { s -> workout?.let { RepLaps.spans(s, it, run.trainer) } }
}

/**
 * The comparison table (feature 035, R11): rep N against rep N when the rep lengths match, the longer reps cut into
 * pieces of the shorter length when they don't, and kilometres when there are no reps to compare. Pure.
 */
internal object RepComparer {
    /** A shorter rest at the end of a run is measuring noise, not a last kilometre. */
    private const val MIN_LAST_KM_METERS = 1.0

    fun compare(
        earlier: ComparedRun,
        later: ComparedRun,
    ): CompareTable {
        val a = earlier.workout
        val b = later.workout
        val byRep =
            when {
                a == null || b == null -> null
                a.minutes == b.minutes -> table(TableMode.REPS, reps(earlier, a), reps(later, b))
                else -> {
                    val minutes = minOf(a.minutes, b.minutes)
                    table(TableMode.PIECES, pieces(earlier, a, minutes), pieces(later, b, minutes))?.copy(
                        pieceMinutes = minutes,
                        piecesRunId = (if (a.minutes > b.minutes) earlier else later).run.id,
                    )
                }
            }
        return byRep ?: requireNotNull(table(TableMode.KM, kilometres(earlier), kilometres(later))) { "never missing" }
    }

    /** Null when either run's efforts weren't found. A single null effort keeps its row number. */
    private fun table(
        mode: TableMode,
        a: List<Effort?>?,
        b: List<Effort?>?,
    ): CompareTable? {
        if (a == null || b == null) return null
        val count = maxOf(a.size, b.size)
        val rows = (0 until count).map { CompareRow(a.getOrNull(it)?.metrics, b.getOrNull(it)?.metrics) }
        return CompareTable(mode, CompareRow(total(a), total(b)).takeIf { rows.isNotEmpty() }, rows)
    }

    private fun total(efforts: List<Effort?>): Metrics? = efforts.filterNotNull().reduceOrNull(Effort::plus)?.metrics

    /** Over the time each rep was really run, so one that was cut short counts as short. */
    private fun reps(
        side: ComparedRun,
        workout: RunType.Workout,
    ): List<Effort>? {
        val laps = side.run.laps.orEmpty()
        return if (side.stream != null) {
            side.repSpans?.map { Effort.of(side.stream, it.start.toDouble(), it.end.toDouble()) }
        } else {
            RepLaps.find(laps, workout, side.run.trainer)?.map { Effort.of(laps[it]) }
        }
    }

    /** Each rep cut from its start into pieces of [minutes]; what is left past the last whole piece is ignored. */
    private fun pieces(
        side: ComparedRun,
        workout: RunType.Workout,
        minutes: Int,
    ): List<Effort?>? {
        val stream = side.stream ?: return null
        val seconds = minutes * SECONDS_PER_MINUTE
        return side.repSpans?.flatMap { rep ->
            (0 until workout.minutes / minutes).map { piece ->
                val start = rep.start + piece * seconds
                val end = minOf(start + seconds, rep.end)
                if (start < rep.end) Effort.of(stream, start.toDouble(), end.toDouble()) else null
            }
        }
    }

    private fun kilometres(side: ComparedRun): List<Effort> =
        side.stream?.let(::kilometres) ?: side.run.splits
            .orEmpty()
            .sortedBy { it.index }
            .map { Effort.of(it) }

    /** Pauses don't count, as in the stored splits. */
    private fun kilometres(stream: RunStream): List<Effort> {
        val count = ceil((stream.curve.distance.last() - MIN_LAST_KM_METERS) / METERS_PER_KM).toInt()
        val edges = (0 until count).map { stream.curve.timeAt(it * METERS_PER_KM) } + stream.end.toDouble()
        val pauses =
            stream.speed.times
                .map { it.value.toDouble() }
                .zipWithNext()
                .filter { (start, end) -> end - start > HrHistogramBuilder.MAX_SAMPLE_GAP_SECONDS }
        return edges.zipWithNext { from, to ->
            val paused = pauses.sumOf { (start, end) -> maxOf(minOf(end, to) - maxOf(start, from), 0.0) }
            Effort.of(stream, from, to).let { it.copy(seconds = it.seconds - paused) }
        }
    }
}
