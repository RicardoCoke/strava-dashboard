package app.stravadashboard.testsupport

import app.stravadashboard.config.AppConfig
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.HrDriftResult
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RUN_SPORT_TYPE
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.StreamPaceResult
import app.stravadashboard.domain.ports.ActivitySummary
import app.stravadashboard.domain.trainingload.HrZones
import app.stravadashboard.domain.trainingload.TrainingLoad
import app.stravadashboard.domain.trainingload.TrainingLoadCalculator
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

// All data here is invented.

val TEST_ZONE: ZoneId = ZoneOffset.UTC

/** Thursday 2026-10-29, 10:00 UTC: the fixed "today" used by the spec examples. */
val NOW: Instant = Instant.parse("2026-10-29T10:00:00Z")

/** A cut-over before every test date, for tests that aren't about it (feature 021). */
val NO_CUT_OVER: LocalDate = LocalDate.of(2000, 1, 1)
val TODAY: LocalDate = LocalDate.of(2026, 10, 29)

fun fixedClock(instant: Instant = NOW): Clock = Clock.fixed(instant, TEST_ZONE)

/** Test builder: every field has a default so each test names only what it cares about. */
@Suppress("LongParameterList")
fun run(
    id: Long = 1,
    date: LocalDate = TODAY,
    name: String = "Morning Run",
    distanceMeters: Double = 10_000.0,
    heartRate: Double? = 145.0,
    trainer: Boolean = false,
    description: String? = null,
    laps: List<Lap>? = emptyList(),
    sportType: String = RUN_SPORT_TYPE,
    streamPace: StreamPaceResult? = null,
    startLocal: LocalDateTime = date.atTime(7, 0),
    hrHistogram: HrHistogramResult? = null,
    // A detail fetched by this version (008) always has a moving time; null only when laps are null.
    movingSeconds: Int? = if (laps == null) null else 3000,
    hrDrift: HrDriftResult? = null,
    // A detail fetched by this version (016) always stores its splits (empty when Strava sent none).
    splits: List<Split>? = if (laps == null) null else emptyList(),
): RunActivity =
    RunActivity(
        id = ActivityId(id),
        name = name,
        sportType = sportType,
        startUtc = startLocal.toInstant(ZoneOffset.UTC),
        startLocal = startLocal,
        distance = Meters(distanceMeters),
        averageHeartRateBpm = heartRate,
        trainer = trainer,
        description = description,
        laps = laps,
        detailFetchedAt = if (laps == null) null else startLocal.toInstant(ZoneOffset.UTC),
        streamPace = streamPace,
        hrHistogram = hrHistogram,
        movingTime = movingSeconds?.let(::Seconds),
        hrDrift = hrDrift,
        splits = splits,
    )

@Suppress("LongParameterList")
fun summary(
    id: Long,
    start: Instant,
    name: String = "Morning Run",
    sportType: String = RUN_SPORT_TYPE,
    trainer: Boolean = false,
    distanceMeters: Double = 10_000.0,
    heartRate: Double? = 150.0,
): ActivitySummary =
    ActivitySummary(
        id = ActivityId(id),
        name = name,
        sportType = sportType,
        startUtc = start,
        startLocal = LocalDateTime.ofInstant(start, ZoneOffset.UTC),
        distance = Meters(distanceMeters),
        averageHeartRateBpm = heartRate,
        trainer = trainer,
    )

fun kmLap(
    index: Int,
    seconds: Int,
    meters: Double = 1000.0,
    heartRate: Double? = null,
): Lap = Lap(index, Seconds(seconds), Meters(meters), heartRate)

/** The training load of [runs], put together as in TrainingLoadService. */
fun trainingLoadOf(
    runs: List<RunActivity>,
    zones: HrZones,
    today: LocalDate,
): TrainingLoad = TrainingLoadCalculator.compute(runs, TrainingLoadCalculator.dailyLoads(runs, zones, today), today)

fun tempDbPath(): String = Files.createTempDirectory("strava-dashboard-test").resolve("test.db").toString()

fun testConfig(dbPath: String = tempDbPath()): AppConfig =
    AppConfig(
        host = "127.0.0.1",
        port = 8080,
        dbPath = dbPath,
        garminApiKey = "invented-garmin-key",
        // Before every test date, so the cut-over doesn't hide test runs; R6 tests set their own.
        garminActivitiesFrom = NO_CUT_OVER,
    )
