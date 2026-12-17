package app.stravadashboard

import app.stravadashboard.api.OtherPersonSync
import app.stravadashboard.api.calendarRoutes
import app.stravadashboard.api.efficiencyFactorRoutes
import app.stravadashboard.api.gymRoutes
import app.stravadashboard.api.longRunDriftRoutes
import app.stravadashboard.api.marathonPaceRoutes
import app.stravadashboard.api.normalizedVo2maxRoutes
import app.stravadashboard.api.raceDayFormRoutes
import app.stravadashboard.api.ringsRoutes
import app.stravadashboard.api.runWeatherRoutes
import app.stravadashboard.api.runningDashboardRoutes
import app.stravadashboard.api.syncRoutes
import app.stravadashboard.api.trainingLoadRoutes
import app.stravadashboard.api.trainingPlanRoutes
import app.stravadashboard.api.vo2maxRoutes
import app.stravadashboard.api.weeklySummaryRoutes
import app.stravadashboard.api.weightRoutes
import app.stravadashboard.api.wellnessRoutes
import app.stravadashboard.api.withingsRoutes
import app.stravadashboard.api.workoutCompareRoutes
import app.stravadashboard.config.LthrSetting
import app.stravadashboard.config.PersonSettings
import app.stravadashboard.config.WeatherLocation
import app.stravadashboard.domain.BackgroundSync
import app.stravadashboard.domain.CallBudget
import app.stravadashboard.domain.RunningDashboardService
import app.stravadashboard.domain.SyncService
import app.stravadashboard.domain.calendar.CalendarService
import app.stravadashboard.domain.efficiency.EfficiencyFactorService
import app.stravadashboard.domain.gym.GymService
import app.stravadashboard.domain.longrundrift.LongRunDriftService
import app.stravadashboard.domain.marathonpace.MarathonPaceService
import app.stravadashboard.domain.ports.TrainingPlanSource
import app.stravadashboard.domain.racedayform.RaceDayFormService
import app.stravadashboard.domain.rings.RingsService
import app.stravadashboard.domain.rings.RingsSync
import app.stravadashboard.domain.trainingload.TrainingLoadService
import app.stravadashboard.domain.trainingplan.TrainingPlanService
import app.stravadashboard.domain.vo2max.Vo2maxService
import app.stravadashboard.domain.vo2max.normalized.NormalizedVo2maxService
import app.stravadashboard.domain.weather.RunWeatherService
import app.stravadashboard.domain.weeklysummary.WeeklySummaryService
import app.stravadashboard.domain.weight.WeightService
import app.stravadashboard.domain.weight.WeightSync
import app.stravadashboard.domain.wellness.WellnessService
import app.stravadashboard.domain.wellness.WellnessSync
import app.stravadashboard.domain.workoutcompare.WorkoutCompareService
import app.stravadashboard.garmin.GarminActivitySource
import app.stravadashboard.garmin.GarminConnect
import app.stravadashboard.garmin.GarminWeightSource
import app.stravadashboard.garmin.GarminWellnessSource
import app.stravadashboard.persistence.DatabaseFactory
import app.stravadashboard.persistence.ExposedRingDayRepository
import app.stravadashboard.persistence.ExposedRunRepository
import app.stravadashboard.persistence.ExposedSickDayRepository
import app.stravadashboard.persistence.ExposedSyncStateRepository
import app.stravadashboard.persistence.ExposedWeightRepository
import app.stravadashboard.persistence.ExposedWellnessRepository
import app.stravadashboard.persistence.ExposedWithingsLinkRepository
import app.stravadashboard.persistence.GymWorkoutFileSource
import app.stravadashboard.weather.OpenMeteoClient
import app.stravadashboard.withings.WithingsClient
import app.stravadashboard.withings.WithingsConnector
import app.stravadashboard.withings.WithingsWeightSource
import io.ktor.client.engine.HttpClientEngine
import io.ktor.server.application.Application
import io.ktor.server.routing.Route
import kotlinx.coroutines.CoroutineScope
import java.time.Clock
import java.time.ZoneId

/** One person's database (feature 019). The tables are the same for everyone, and only the file differs. */
internal class PersonStores(
    dbPath: String,
) {
    private val database = DatabaseFactory.connect(dbPath)
    val runs = ExposedRunRepository(database)
    val syncState = ExposedSyncStateRepository(database)
    val wellness = ExposedWellnessRepository(database)
    val ringDays = ExposedRingDayRepository(database)
    val sickDays = ExposedSickDayRepository(database)
    val weight = ExposedWeightRepository(database)
    val withingsLink = ExposedWithingsLinkRepository(database)
}

/** What both people share. */
@Suppress("LongParameterList")
internal class SharedDeps(
    val weatherHome: WeatherLocation?,
    val raceLocation: WeatherLocation?,
    val weatherSource: OpenMeteoClient?,
    val scope: CoroutineScope,
    val garminEngine: HttpClientEngine?,
    val clock: Clock,
    val zone: ZoneId,
    val withingsEngine: HttpClientEngine?,
)

/** One person's complete backend: the same services, on their own store, Garmin key and settings. */
internal class PersonStack(
    val otherSync: OtherPersonSync,
    val routes: Route.(other: OtherPersonSync?) -> Unit,
)

// Wiring only, as module() was before it.
@Suppress("LongMethod")
internal fun Application.personStack(
    settings: PersonSettings,
    stores: PersonStores,
    planSource: TrainingPlanSource,
    deps: SharedDeps,
): PersonStack {
    val (clock, zone) = deps.clock to deps.zone
    val runs = stores.runs
    val garmin = settings.garminApiKey?.let { GarminConnect(managedHttpClient(deps.garminEngine), it, clock) }
    // One budget and one FIT cache per person, shared by the sync and the compare page (feature 025).
    val budget = CallBudget(clock)
    // Withings runs in the Garmin wellness refresh (033), so it needs a Garmin key; AppConfig enforces that too.
    // Its bodies are read as text and decoded by the client, whatever their content type.
    val withings =
        settings.withings?.takeIf { garmin != null }?.let {
            WithingsClient(managedHttpClient(deps.withingsEngine, decodesJson = false), it, clock)
        }
    val weightSync =
        garmin?.let {
            val source =
                withings?.let { client ->
                    WithingsWeightSource(client, stores.withingsLink, GarminWeightSource(it), clock, zone)
                } ?: GarminWeightSource(it)
            WeightSync(source, stores.weight, clock, zone)
        }
    val (activities, sync) =
        garmin?.let {
            val source = GarminActivitySource(it, clock, zone)
            source to backgroundSync(it, source, budget, settings, stores, deps, requireNotNull(weightSync))
        } ?: (null to null)
    val compare =
        WorkoutCompareService(
            runs,
            activities,
            budget,
            stores.syncState,
            settings.garminActivitiesFrom,
            settings.lthr,
            clock,
        )
    val plan = TrainingPlanService(planSource, settings.trainingPlanStartDate, clock, zone)
    val load = TrainingLoadService(settings.lthr, runs, clock, zone)
    val marathonPace =
        MarathonPaceService(settings.marathonPace, settings.trainingPlanStartDate, plan, runs, clock, zone)
    return PersonStack(OtherPersonSync(sync)) { other ->
        runningDashboardRoutes(RunningDashboardService(runs, settings.lthr, clock, zone))
        syncRoutes(sync, other)
        trainingPlanRoutes(plan)
        trainingLoadRoutes(load)
        calendarRoutes(CalendarService(settings.lthr, runs, clock, zone))
        raceDayFormRoutes(RaceDayFormService(settings.lthr, runs, plan, clock, zone))
        vo2maxRoutes(Vo2maxService(settings.maxHr, runs, clock, zone))
        normalizedVo2maxRoutes(NormalizedVo2maxService(settings.maxHr, runs, clock, zone))
        longRunDriftRoutes(LongRunDriftService(runs, clock, zone))
        efficiencyFactorRoutes(EfficiencyFactorService(runs, clock, zone))
        marathonPaceRoutes(marathonPace)
        wellnessRoutes(WellnessService(garmin != null, stores.wellness, load, clock, zone))
        ringsRoutes(RingsService(garmin != null, stores.wellness, stores.ringDays, stores.sickDays, clock, zone))
        weeklySummaryRoutes(WeeklySummaryService(settings.lthr, runs, stores.wellness, clock, zone))
        runWeatherRoutes(
            RunWeatherService(deps.weatherHome, deps.raceLocation, deps.weatherSource, plan, clock, zone),
        )
        workoutCompareRoutes(compare)
        weightRoutes(WeightService(stores.weight, clock, zone, withings?.let { stores.withingsLink }))
        gymRoutes(GymService(GymWorkoutFileSource(settings.gymWorkoutsDir)))
        if (withings != null && weightSync != null) {
            withingsRoutes(WithingsConnector(withings, stores.withingsLink, weightSync, clock, zone))
        }
    }
}

/**
 * Activities (feature 021), then resting HR, HRV (015) and ring days (020) from the person's Garmin account, and
 * weigh-ins (032) through [weight], from Garmin or Withings (033).
 */
@Suppress("LongParameterList")
private fun backgroundSync(
    garmin: GarminConnect,
    activities: GarminActivitySource,
    budget: CallBudget,
    settings: PersonSettings,
    stores: PersonStores,
    deps: SharedDeps,
    weight: WeightSync,
): BackgroundSync {
    val (clock, zone) = deps.clock to deps.zone
    val from = settings.garminActivitiesFrom
    val syncService = SyncService(activities, stores.runs, stores.syncState, clock, zone, from, budget)
    val source = GarminWellnessSource(garmin)
    val lthr = (settings.lthr as? LthrSetting.Valid)?.lthr
    val rings = RingsSync(source, stores.ringDays, lthr, clock, zone, stores.sickDays)
    val wellness = WellnessSync(source, stores.wellness, clock, zone, rings, weight)
    return BackgroundSync(syncService, stores.runs, stores.syncState, budget, clock, deps.scope, from, wellness)
}
