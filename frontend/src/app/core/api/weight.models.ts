// The JSON contract of GET /api/weight (feature 032). Mirrors backend api/WeightDtos.kt.

export type WeightRange = 7 | 30 | 60 | 90;

export interface WeightDay {
  date: string;
  weightKg: number | null;
  trendKg: number | null;
  bandLowerKg: number | null;
  bandUpperKg: number | null;
}

export interface WeightWeek {
  weekStart: string;
  weekEnd: string;
  averageKg: number | null;
  changeKg: number | null;
  inProgress: boolean;
}

export interface WeightResponse {
  days: WeightDay[];
  weeks: WeightWeek[];
}

/** Light check: days and weeks are arrays; each day has a string date, each week a string weekStart. */
export function isWeightResponse(value: unknown): value is WeightResponse {
  const body = value as Partial<WeightResponse> | null;
  return (
    Array.isArray(body?.days) &&
    Array.isArray(body?.weeks) &&
    body.days.every((day) => typeof day?.date === 'string') &&
    body.weeks.every((week) => typeof week?.weekStart === 'string')
  );
}
