package app.stravadashboard.api

import app.stravadashboard.domain.gym.GymBlock
import app.stravadashboard.domain.gym.GymExercise
import app.stravadashboard.domain.gym.GymWorkout

private const val WARM_UP_KEY = "warmup"
private const val WARM_UP_LABEL = "Warm-up"

fun List<GymWorkout>.toDto(): GymResponse =
    GymResponse(
        map { workout ->
            GymWorkoutDto(
                title = workout.title,
                subtitle = workout.subtitle,
                totalSets = workout.totalSets,
                muscles = workout.muscles.map { (group, sets) -> GymMuscleDto(group.key, group.label, sets) },
                blocks = workout.blocks.map { it.toDto() },
            )
        },
    )

private fun GymBlock.toDto(): GymBlockDto = GymBlockDto(name, groupLabel, sets, exercises.map { it.toDto() })

private fun GymExercise.toDto(): GymExerciseDto =
    GymExerciseDto(
        name = row.name,
        group = group?.key ?: WARM_UP_KEY,
        groupLabel = group?.label ?: WARM_UP_LABEL,
        prescription = row.prescription,
        load = row.load,
        rest = row.rest,
        cue = row.cue,
    )
