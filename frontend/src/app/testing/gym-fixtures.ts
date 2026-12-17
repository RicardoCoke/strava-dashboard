import { GymBlock, GymExercise, GymResponse, GymWorkout } from '../core/api/gym.models';

// All workouts here are invented.

export function gymExercise(overrides: Partial<GymExercise> = {}): GymExercise {
  return {
    name: 'Box jump',
    group: 'plyo',
    groupLabel: 'Plyo',
    prescription: '3 × 4',
    load: 'Bodyweight',
    rest: '60 s',
    cue: 'Step down between reps',
    ...overrides,
  };
}

export function gymBlock(overrides: Partial<GymBlock> = {}): GymBlock {
  return { name: 'Plyos', groupLabel: 'Plyo', sets: 3, exercises: [gymExercise()], ...overrides };
}

export const GYM_WORKOUT_A: GymWorkout = {
  title: 'Workout A',
  subtitle: 'Heavy · ~40 min',
  totalSets: 13,
  muscles: [
    { group: 'legs', label: 'Legs', sets: 6 },
    { group: 'calf', label: 'Calf', sets: 4 },
    { group: 'plyo', label: 'Plyo', sets: 3 },
  ],
  blocks: [
    gymBlock({
      name: 'Warm-up',
      groupLabel: null,
      sets: null,
      exercises: [
        gymExercise({
          name: 'Leg swings',
          group: 'warmup',
          groupLabel: 'Warm-up',
          prescription: '10/leg',
          load: null,
          rest: null,
          cue: null,
        }),
      ],
    }),
    gymBlock({
      exercises: [
        gymExercise({
          name: 'Single-leg hop',
          prescription: '3 × 6/leg',
          rest: '45 s',
          cue: 'Quiet landings',
        }),
      ],
    }),
    gymBlock({
      name: 'Strength',
      groupLabel: 'Legs',
      sets: 6,
      exercises: [
        gymExercise({
          name: 'Goblet squat',
          group: 'legs',
          groupLabel: 'Legs',
          prescription: '3 × 8',
          load: null,
        }),
        gymExercise({
          name: 'Step-up',
          group: 'legs',
          groupLabel: 'Legs',
          prescription: '3 × 6/leg',
          load: null,
        }),
      ],
    }),
    gymBlock({
      name: 'At home',
      groupLabel: 'Calf',
      sets: 4,
      exercises: [
        gymExercise({
          name: 'Heel raise',
          group: 'calf',
          groupLabel: 'Calf',
          prescription: '4 × 15',
          cue: null,
        }),
      ],
    }),
  ],
};

export const GYM_WORKOUT_B: GymWorkout = {
  title: 'Workout B',
  subtitle: null,
  totalSets: 1,
  muscles: [{ group: 'other', label: 'Other', sets: 1 }],
  blocks: [
    gymBlock({
      name: 'Core',
      groupLabel: 'Other',
      sets: 1,
      exercises: [
        gymExercise({
          name: 'Pallof press',
          group: 'other',
          groupLabel: 'Other',
          prescription: '1 × 10',
        }),
      ],
    }),
  ],
};

export const GYM_BODY: GymResponse = { workouts: [GYM_WORKOUT_A, GYM_WORKOUT_B] };
