// GET /api/workout-compare/runs and GET /api/workout-compare (docs/features/035-compare-stacked-graphs/specs.md).
// Mirrors backend/src/main/kotlin/app/stravadashboard/api/WorkoutCompareDtos.kt.

import { HeartRateZones } from './heart-rate-zones.models';
import { isObject } from './json';

export type CompareFilter = 'all' | 'workouts' | 'long' | 'easy';

export interface CompareRunItem {
  id: number;
  date: string;
  name: string;
  typeKey: string;
  distanceKm: number;
  averagePaceSecondsPerKm: number | null;
  treadmill: boolean;
}

export interface CompareRunsResponse {
  runs: CompareRunItem[];
}

export type CoarseReason =
  | 'notConfigured'
  | 'beforeGarmin'
  | 'noDetailFile'
  | 'callLimit'
  | 'rateLimited'
  | 'garminUnavailable';

export interface CoarseInfo {
  reason: CoarseReason;
  runId: number | null;
  retryAfter: string | null;
}

/** Stands for the 10 seconds (or the kilometre) that ends at its position. All four null is a gap in the line. */
export interface ComparePoint {
  distanceKm: number;
  timeSeconds: number;
  paceSecondsPerKm: number | null;
  heartRateBpm: number | null;
  powerWatts: number | null;
  cadenceSpm: number | null;
}

/** One lap, or one rep or recovery in the intervals-only view, on the same axis as the points. */
export interface LapBlock {
  startKm: number;
  endKm: number;
  startSeconds: number;
  endSeconds: number;
  durationSeconds: number;
  paceSecondsPerKm: number | null;
  powerWatts: number | null;
  heartRateBpm: number | null;
  /** 1 to 7. */
  zone: number | null;
  lthrPercent: number | null;
}

/** What one run draws in the graphs. */
export interface CompareChart {
  points: ComparePoint[];
  laps: LapBlock[];
}

export interface CompareStats {
  distanceKm: number;
  movingTimeSeconds: number | null;
  averagePaceSecondsPerKm: number | null;
  averageHeartRateBpm: number | null;
  elevationGainMeters: number | null;
  efficiencyFactor: number | null;
  hrDriftPct: number | null;
}

export interface ZoneShare {
  seconds: number;
  percent: number;
}

export interface CompareRun extends CompareChart {
  id: number;
  date: string;
  name: string;
  typeKey: string;
  treadmill: boolean;
  stats: CompareStats;
  /** Z1 to Z7 over the whole run. */
  zoneTime: ZoneShare[] | null;
}

export interface IntervalsUnavailable {
  reason: 'notBothWorkouts' | 'noDetailedData' | 'repsNotFound';
  runId: number | null;
}

export interface CompareCell {
  paceSecondsPerKm: number | null;
  heartRateBpm: number | null;
  powerWatts: number | null;
  cadenceSpm: number | null;
}

/** Differences are later − earlier: negative means the later run was faster, or had a lower HR, power or cadence. */
export interface CompareRow {
  earlier: CompareCell | null;
  later: CompareCell | null;
  paceDiffSecondsPerKm: number | null;
  heartRateDiffBpm: number | null;
  powerDiffWatts: number | null;
  cadenceDiffSpm: number | null;
}

export interface CompareTable {
  mode: 'reps' | 'pieces' | 'km';
  pieceMinutes: number | null;
  piecesRunId: number | null;
  /** Null only when there are no rows. */
  average: CompareRow | null;
  rows: CompareRow[];
}

/** Every pair is [earlier, later]. */
export interface WorkoutCompareResponse {
  resolution: 'stream' | 'splits';
  coarse: CoarseInfo | null;
  /** Null when the LTHR isn't set or is invalid. */
  zones: HeartRateZones | null;
  runs: [CompareRun, CompareRun];
  /** Rep N of both runs starts at the same position. Null exactly when intervalsUnavailable isn't. */
  intervals: [CompareChart, CompareChart] | null;
  intervalsUnavailable: IntervalsUnavailable | null;
  table: CompareTable;
}

/** Light shape checks, so an unexpected 200 body shows the error state instead of a broken page. */
export function isCompareRunsResponse(value: unknown): value is CompareRunsResponse {
  const runs = isObject(value) ? value['runs'] : null;
  return (
    Array.isArray(runs) &&
    runs.every(
      (run) => isObject(run) && typeof run['id'] === 'number' && typeof run['date'] === 'string',
    )
  );
}

export function isWorkoutCompareResponse(value: unknown): value is WorkoutCompareResponse {
  const runs = isObject(value) ? value['runs'] : null;
  return (
    isObject(value) &&
    typeof value['resolution'] === 'string' &&
    Array.isArray(runs) &&
    runs.length === 2 &&
    runs.every(
      (run) =>
        isObject(run) &&
        isObject(run['stats']) &&
        Array.isArray(run['points']) &&
        Array.isArray(run['laps']),
    ) &&
    isObject(value['table']) &&
    Array.isArray(value['table']['rows'])
  );
}
