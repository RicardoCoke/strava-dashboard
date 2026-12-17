import { isObject } from './json';

// The JSON contract of GET /api/gym (feature 036). Mirrors backend api/GymDtos.kt.
export type MuscleGroupKey = 'legs' | 'calf' | 'plyo' | 'core' | 'other';
export type ExerciseGroupKey = MuscleGroupKey | 'warmup';

export interface GymMuscle {
  group: MuscleGroupKey;
  label: string;
  sets: number;
}

export interface GymExercise {
  name: string;
  group: ExerciseGroupKey;
  groupLabel: string;
  prescription: string | null;
  load: string | null;
  rest: string | null;
  cue: string | null;
}

export interface GymBlock {
  name: string;
  /** "Legs + Calf"; null when every row is warm-up. */
  groupLabel: string | null;
  /** Working sets; null when every row is warm-up. */
  sets: number | null;
  exercises: GymExercise[];
}

export interface GymWorkout {
  title: string;
  subtitle: string | null;
  totalSets: number;
  muscles: GymMuscle[];
  blocks: GymBlock[];
}

export interface GymResponse {
  workouts: GymWorkout[];
}

/** Light check: workouts is an array; each has a string title, a number totalSets and arrays muscles and blocks. */
export function isGymResponse(value: unknown): value is GymResponse {
  return (
    isObject(value) &&
    Array.isArray(value['workouts']) &&
    value['workouts'].every(
      (workout: unknown) =>
        isObject(workout) &&
        typeof workout['title'] === 'string' &&
        typeof workout['totalSets'] === 'number' &&
        Array.isArray(workout['muscles']) &&
        Array.isArray(workout['blocks']),
    )
  );
}
