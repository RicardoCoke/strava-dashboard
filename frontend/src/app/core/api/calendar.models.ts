// The JSON contract of GET /api/calendar (docs/features/031-calendar/specs.md).
// Mirrors backend/src/main/kotlin/app/stravadashboard/api/CalendarDtos.kt.

export type WeekKind = 'next' | 'current' | 'past';
export type ZoneMix = 'Base' | 'Polarized' | 'Pyramid' | 'Threshold';

/** Seconds in each of the training load zones (005). */
export interface ZoneSeconds {
  easy: number;
  subt: number;
  hard: number;
}

export interface CalendarRun {
  id: number;
  /** User-written; may be empty. */
  name: string;
  movingTimeSeconds: number | null;
  distanceKm: number;
  averageHeartRateBpm: number | null;
  paceSecondsPerKm: number | null;
  /** Only old Strava runs have one. */
  gapSecondsPerKm: number | null;
  load: number | null;
  zoneSeconds: ZoneSeconds | null;
}

export interface CalendarDay {
  /** ISO local date. */
  date: string;
  isToday: boolean;
  runs: CalendarRun[];
}

export interface WeekTotals {
  movingTimeSeconds: number;
  distanceKm: number;
  load: number | null;
  elevationGainMeters: number | null;
  fitness: number | null;
  fatigue: number | null;
  form: number | null;
  rampPercent: number | null;
  rampWarning: boolean;
  zoneMix: ZoneMix | null;
}

export interface CalendarWeek {
  /** ISO local date (Monday). */
  weekStart: string;
  /** ISO local date (Sunday). */
  weekEnd: string;
  kind: WeekKind;
  /** Null only for next week. */
  totals: WeekTotals | null;
  /** Exactly 7, Monday to Sunday. */
  days: CalendarDay[];
}

export interface CalendarResponse {
  hasOlder: boolean;
  /** Next week first, then the current week, then older weeks. */
  weeks: CalendarWeek[];
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

/** A light shape check, so an unexpected 200 body shows the error state instead of breaking the page. */
export function isCalendarResponse(value: unknown): value is CalendarResponse {
  return (
    isObject(value) &&
    typeof value['hasOlder'] === 'boolean' &&
    Array.isArray(value['weeks']) &&
    value['weeks'].every(
      (week) =>
        isObject(week) && typeof week['weekStart'] === 'string' && Array.isArray(week['days']),
    )
  );
}
