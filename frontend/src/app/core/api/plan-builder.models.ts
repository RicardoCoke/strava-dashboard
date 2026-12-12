// POST /api/plan-builder/preview (docs/features/027-plan-builder/specs.md).
import { DayOfWeek } from './training-plan.models';

export type SessionType = 'easy' | 'long' | 'subt' | 'race' | 'bike' | 'swim' | 'gym';

/** km in km, every other number in minutes; `null` when empty. A type ignores fields it doesn't use. */
export interface DraftSession {
  type: SessionType;
  km: number | null;
  minutes: number | null;
  wuCdMinutes: number | null;
  reps: number | null;
  repMinutes: number | null;
}

/** `am` or `pm` null is an empty slot (Rest). */
export interface DraftDay {
  note: string;
  am: DraftSession | null;
  pm: DraftSession | null;
}

/** Monday to Sunday, always 7 days. */
export interface DraftWeek {
  days: DraftDay[];
}

/** Pace fields as typed (`m:ss`), `''` when blank; `min` and `max` only count when `isRange`. */
export interface DraftPace {
  label: string;
  isRange: boolean;
  target: string;
  min: string;
  max: string;
}

/** `raceDate` is `''` or `YYYY-MM-DD`; `weeks` run from week 1 to the race week. */
export interface PlanPreviewRequest {
  raceDate: string;
  paces: DraftPace[];
  weeks: DraftWeek[];
}

export type PlanSlot = 'am' | 'pm';

/** A slot issue has `week` (1-based), `day` and `slot`; a pace issue has `pace`; a plan issue has neither. */
export interface PlanIssue {
  week: number | null;
  day: DayOfWeek | null;
  slot: PlanSlot | null;
  pace: string | null;
  message: string;
}

export interface DayPreview {
  distanceKm: number;
  amKm: number | null;
  pmKm: number | null;
}

export interface WeekPreview {
  distanceKm: number;
  easyPercent: number;
  subtPercent: number;
  days: DayPreview[];
}

/** `csv` and `fileName` are set exactly when `issues` is empty. */
export interface PlanPreviewResponse {
  startDate: string | null;
  weeks: WeekPreview[];
  issues: PlanIssue[];
  csv: string | null;
  fileName: string | null;
}

export function isPlanPreviewResponse(body: unknown): body is PlanPreviewResponse {
  if (typeof body !== 'object' || body === null) {
    return false;
  }
  const preview = body as Record<string, unknown>;
  return (
    Array.isArray(preview['weeks']) &&
    Array.isArray(preview['issues']) &&
    (typeof preview['csv'] === 'string' || preview['csv'] === null)
  );
}
