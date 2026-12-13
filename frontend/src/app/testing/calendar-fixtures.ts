import {
  CalendarResponse,
  CalendarRun,
  CalendarWeek,
  WeekKind,
  WeekTotals,
} from '../core/api/calendar.models';
import { RunWeatherDay } from '../core/api/run-weather.models';

// All data here is invented. Today is Wednesday 2026-12-09: this week is 7-13 Dec, next week 14-20 Dec.

export const TODAY = '2026-12-09';
export const NEXT_MONDAY = '2026-12-14';
export const THIS_MONDAY = '2026-12-07';

export function addDays(isoDate: string, days: number): string {
  const date = new Date(`${isoDate}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

export function calendarRun(overrides: Partial<CalendarRun> = {}): CalendarRun {
  return {
    id: 1,
    name: 'Tempo',
    movingTimeSeconds: 3010,
    distanceKm: 10,
    averageHeartRateBpm: 152,
    paceSecondsPerKm: 301,
    gapSecondsPerKm: null,
    load: 72.2,
    zoneSeconds: { easy: 1800, subt: 1100, hard: 110 },
    ...overrides,
  };
}

export const TOTALS: WeekTotals = {
  movingTimeSeconds: 5530,
  distanceKm: 18,
  load: 114.2,
  elevationGainMeters: 64,
  fitness: 41.3,
  fatigue: 52.6,
  form: -11.3,
  rampPercent: 12,
  rampWarning: true,
  zoneMix: 'Pyramid',
};

/** A week from [weekStart] with the runs of [runs] (by date) on their days. */
export function calendarWeek(
  weekStart: string,
  kind: WeekKind,
  runs: Record<string, CalendarRun[]> = {},
): CalendarWeek {
  const days = [0, 1, 2, 3, 4, 5, 6].map((offset) => {
    const date = addDays(weekStart, offset);
    return { date, isToday: date === TODAY, runs: runs[date] ?? [] };
  });
  return {
    weekStart,
    weekEnd: addDays(weekStart, 6),
    kind,
    totals: kind === 'next' ? null : TOTALS,
    days,
  };
}

/** Next week, this week and [weeks] − 1 past weeks, newest first. */
export function calendarResponse(
  weeks = 12,
  options: { hasOlder?: boolean; runs?: Record<string, CalendarRun[]> } = {},
): CalendarResponse {
  const runs = options.runs ?? { '2026-12-08': [calendarRun()] };
  return {
    hasOlder: options.hasOlder ?? true,
    weeks: [
      calendarWeek(NEXT_MONDAY, 'next', runs),
      ...Array.from({ length: weeks }, (_, back) =>
        calendarWeek(addDays(THIS_MONDAY, -7 * back), back === 0 ? 'current' : 'past', runs),
      ),
    ],
  };
}

export function weatherDay(date: string, overrides: Partial<RunWeatherDay> = {}): RunWeatherDay {
  return {
    date,
    condition: 'rain',
    rainMm: 1.2,
    tempMinC: 4,
    tempMaxC: 11,
    windKmh: 18,
    windFromDeg: 312,
    windFrom: 'NW',
    ...overrides,
  };
}
