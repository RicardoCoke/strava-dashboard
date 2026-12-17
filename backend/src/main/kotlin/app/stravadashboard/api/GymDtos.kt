package app.stravadashboard.api

import kotlinx.serialization.Serializable

/** The JSON contract of `GET /api/gym` (feature 036). Mirrored by frontend `core/api/gym.models.ts`. */
@Serializable
data class GymResponse(
    val workouts: List<GymWorkoutDto>,
)

@Serializable
data class GymWorkoutDto(
    val title: String,
    val subtitle: String?,
    val totalSets: Int,
    val muscles: List<GymMuscleDto>,
    val blocks: List<GymBlockDto>,
)

@Serializable
data class GymMuscleDto(
    val group: String,
    val label: String,
    val sets: Int,
)

@Serializable
data class GymBlockDto(
    val name: String,
    val groupLabel: String?,
    val sets: Int?,
    val exercises: List<GymExerciseDto>,
)

@Serializable
data class GymExerciseDto(
    val name: String,
    val group: String,
    val groupLabel: String,
    val prescription: String?,
    val load: String?,
    val rest: String?,
    val cue: String?,
)
