import { WeightDay, WeightResponse, WeightWeek } from '../core/api/weight.models';

// All weights here are invented.

export function weightDay(overrides: Partial<WeightDay> = {}): WeightDay {
  return {
    date: '2026-12-09',
    weightKg: 82.1,
    trendKg: 82.32,
    bandLowerKg: 81.62,
    bandUpperKg: 82.88,
    ...overrides,
  };
}

export function weightWeek(overrides: Partial<WeightWeek> = {}): WeightWeek {
  return {
    weekStart: '2026-12-07',
    weekEnd: '2026-12-13',
    averageKg: 82.4,
    changeKg: -0.5,
    inProgress: true,
    ...overrides,
  };
}

export const WEIGHT_BODY: WeightResponse = {
  days: [
    weightDay({ date: '2026-12-08', weightKg: 82.5, bandLowerKg: null, bandUpperKg: null }),
    weightDay(),
    weightDay({ date: '2026-12-10', weightKg: null, trendKg: null }),
  ],
  weeks: [
    weightWeek(),
    weightWeek({
      weekStart: '2026-11-30',
      weekEnd: '2026-12-06',
      averageKg: 82.9,
      changeKg: 0.3,
      inProgress: false,
    }),
  ],
  withings: null,
};
