package app.stravadashboard.api

import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val error: String,
    val message: String,
) {
    companion object {
        val PERSON_NOT_CONFIGURED = ErrorResponse("person_not_configured", "This person is not set up.")
        val INTERNAL = ErrorResponse("internal_error", "Something went wrong.")
        val UNKNOWN_HOST = ErrorResponse("unknown_host", "Open this page with the IP address or the .local name.")
        val INVALID_DAYS = ErrorResponse("invalid_days", "days must be 7, 30 or 90.")
        val INVALID_WEIGHT_DAYS = ErrorResponse("invalid_days", "days must be 7, 30, 60 or 90.")
        val INVALID_WEEKS = ErrorResponse("invalid_weeks", "weeks must be a whole number from 1 to 52.")
        val INVALID_SICK_ANSWER =
            ErrorResponse("invalid_sick_answer", "date must be YYYY-MM-DD and answer yes, no or dismissed.")
        val SICK_DAY_NOT_ASKED = ErrorResponse("sick_day_not_asked", "This day is not being asked about.")
        val INVALID_TYPE = ErrorResponse("invalid_type", "type must be all, workouts, long or easy.")
        val INVALID_RUNS = ErrorResponse("invalid_runs", "a and b must be two different run ids.")
        val RUN_NOT_FOUND = ErrorResponse("run_not_found", "Run not found.")
        val INVALID_PLAN_DRAFT = ErrorResponse("invalid_plan_draft", "The plan could not be read.")
        val XSRF_INVALID = ErrorResponse("xsrf_invalid", "Request could not be verified. Reload the page.")
        val TRAINING_PLAN_NOT_CONFIGURED =
            ErrorResponse("training_plan_not_configured", "No training plan is configured.")
        val TRAINING_PLAN_UNAVAILABLE =
            ErrorResponse("training_plan_unavailable", "The training plan file could not be read.")
        val TRAINING_LOAD_NOT_CONFIGURED =
            ErrorResponse("training_load_not_configured", "No threshold heart rate is configured.")

        /** Fixed text: never includes the configured value. */
        val TRAINING_LOAD_INVALID_CONFIG =
            ErrorResponse("training_load_invalid_config", "LTHR_BPM is not a whole number between 100 and 220.")

        /** Fixed text: never includes the configured value. */
        val VO2MAX_INVALID_CONFIG =
            ErrorResponse("vo2max_invalid_config", "MAX_HR_BPM is not a whole number between 120 and 230.")

        val RACE_DAY_FORM_MISSING_PLAN =
            ErrorResponse("race_day_form_missing_plan", "No training plan is configured.")
        val RACE_DAY_FORM_MISSING_LTHR =
            ErrorResponse("race_day_form_missing_lthr", "No threshold heart rate is configured.")
        val RACE_DAY_FORM_MISSING_BOTH =
            ErrorResponse(
                "race_day_form_missing_plan_and_lthr",
                "No training plan or threshold heart rate is configured.",
            )

        /** Fixed texts: never the configured value, the parser reason or the file path. */
        val RACE_DAY_FORM_INVALID_LTHR =
            ErrorResponse("race_day_form_invalid_config", "LTHR_BPM is not a whole number between 100 and 220.")
        val RACE_DAY_FORM_INVALID_PLAN =
            ErrorResponse("race_day_form_invalid_config", "The training plan file has a problem.")
        val RACE_DAY_FORM_PLAN_UNAVAILABLE =
            ErrorResponse("race_day_form_plan_unavailable", "The training plan file could not be read.")
        val WELLNESS_NOT_CONFIGURED = ErrorResponse("wellness_not_configured", "Garmin Connect is not connected.")
        val WITHINGS_NOT_CONNECTED = ErrorResponse("withings_not_connected", "Withings is not connected.")
        val WITHINGS_UNAVAILABLE = ErrorResponse("withings_unavailable", "Couldn't sync with Withings.")
        val WEATHER_NOT_CONFIGURED = ErrorResponse("weather_not_configured", "No weather location is configured.")
        val WEATHER_UNAVAILABLE = ErrorResponse("weather_unavailable", "The weather forecast is unavailable.")
        val GYM_UNAVAILABLE = ErrorResponse("gym_unavailable", "The gym workout files could not be read.")

        /** [reason] comes from the plan parser and never contains the file path or cell values. */
        fun trainingPlanInvalid(reason: String): ErrorResponse = ErrorResponse("training_plan_invalid", reason)

        /** [reason] comes from the gym parser or service: a file name and row number, never a path or cell value. */
        fun gymInvalid(reason: String): ErrorResponse = ErrorResponse("gym_invalid", reason)
    }
}
