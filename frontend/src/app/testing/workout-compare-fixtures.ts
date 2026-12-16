import {
  ComparePoint,
  CompareRun,
  CompareRunItem,
  CompareTable,
  LapBlock,
  WorkoutCompareResponse,
  ZoneShare,
} from '../core/api/workout-compare.models';
import { LTHR_175_ZONES } from './dashboard-fixtures';

// All runs here are invented.

export function compareRunItem(overrides: Partial<CompareRunItem> = {}): CompareRunItem {
  return {
    id: 2,
    date: '2026-11-24',
    name: '8x3min hills',
    typeKey: '8x3min',
    distanceKm: 10.1,
    averagePaceSecondsPerKm: 306,
    treadmill: false,
    ...overrides,
  };
}

export const COMPARE_RUNS: CompareRunItem[] = [
  compareRunItem(),
  compareRunItem({
    id: 1,
    date: '2026-11-10',
    name: '5x6min threshold',
    typeKey: '5x6min',
    distanceKm: 11.2,
  }),
  compareRunItem({
    id: 3,
    date: '2026-11-08',
    name: '',
    typeKey: 'easy',
    treadmill: true,
    averagePaceSecondsPerKm: null,
  }),
];

function point(
  distanceKm: number,
  timeSeconds: number,
  values: [number | null, number | null, number | null, number | null],
): ComparePoint {
  const [paceSecondsPerKm, powerWatts, heartRateBpm, cadenceSpm] = values;
  return { distanceKm, timeSeconds, paceSecondsPerKm, powerWatts, heartRateBpm, cadenceSpm };
}

/** Points without power. */
export function withoutPower(points: ComparePoint[]): ComparePoint[] {
  return points.map((p) => ({ ...p, powerWatts: null }));
}

/** A 6-minute lap of 1 km in zone 4, unless overridden. */
export function lap(overrides: Partial<LapBlock> = {}): LapBlock {
  return {
    startKm: 0,
    endKm: 1,
    startSeconds: 0,
    endSeconds: 360,
    durationSeconds: 360,
    paceSecondsPerKm: 250,
    powerWatts: 285,
    heartRateBpm: 165,
    zone: 4,
    lthrPercent: 94,
    ...overrides,
  };
}

const ZONE_TIME: ZoneShare[] = [
  { seconds: 1800, percent: 60 },
  { seconds: 600, percent: 20 },
  { seconds: 300, percent: 10 },
  { seconds: 240, percent: 8 },
  { seconds: 60, percent: 2 },
  { seconds: 0, percent: 0 },
  { seconds: 0, percent: 0 },
];

/** 2 km in 10 minutes: an easy kilometre, then a fast one. */
function run(overrides: Partial<CompareRun>): CompareRun {
  return {
    id: 1,
    date: '2026-11-10',
    name: '5x6min threshold',
    typeKey: '5x6min',
    treadmill: false,
    stats: {
      distanceKm: 11.2,
      movingTimeSeconds: 3480,
      averagePaceSecondsPerKm: 311,
      averageHeartRateBpm: 149,
      elevationGainMeters: 38,
      efficiencyFactor: 1.296,
      hrDriftPct: null,
    },
    points: [
      point(0.5, 180, [360, 200, 139, 170]),
      point(1, 360, [360, 201, 141, 171]),
      point(1.5, 480, [240, 285, 165, 178]),
      point(2, 600, [238, 286, null, 179]),
    ],
    laps: [
      lap({ paceSecondsPerKm: 360, powerWatts: 200, heartRateBpm: 140, zone: 1, lthrPercent: 80 }),
      lap({ startKm: 1, endKm: 2, startSeconds: 360, endSeconds: 600, durationSeconds: 240 }),
    ],
    zoneTime: ZONE_TIME,
    ...overrides,
  };
}

export const PIECES: CompareTable = {
  mode: 'pieces',
  pieceMinutes: 3,
  piecesRunId: 1,
  average: {
    earlier: { paceSecondsPerKm: 252, heartRateBpm: 166, powerWatts: 285, cadenceSpm: 178 },
    later: { paceSecondsPerKm: 244, heartRateBpm: 163, powerWatts: 290, cadenceSpm: 178 },
    paceDiffSecondsPerKm: -8,
    heartRateDiffBpm: -3,
    powerDiffWatts: 5,
    cadenceDiffSpm: 0,
  },
  rows: [
    {
      earlier: { paceSecondsPerKm: 251, heartRateBpm: 168, powerWatts: 285, cadenceSpm: null },
      later: { paceSecondsPerKm: 253, heartRateBpm: null, powerWatts: null, cadenceSpm: null },
      paceDiffSecondsPerKm: 2,
      heartRateDiffBpm: null,
      powerDiffWatts: null,
      cadenceDiffSpm: null,
    },
    {
      earlier: { paceSecondsPerKm: 250, heartRateBpm: 171, powerWatts: null, cadenceSpm: null },
      later: null,
      paceDiffSecondsPerKm: null,
      heartRateDiffBpm: null,
      powerDiffWatts: null,
      cadenceDiffSpm: null,
    },
  ],
};

/** The spec's example: an earlier 5x6min cut into 3-minute pieces against a later, shorter 8x3min. */
export function comparison(
  overrides: Partial<WorkoutCompareResponse> = {},
): WorkoutCompareResponse {
  return {
    resolution: 'stream',
    coarse: null,
    zones: LTHR_175_ZONES,
    runs: [
      run({}),
      run({
        id: 2,
        date: '2026-11-24',
        name: '8x3min hills',
        typeKey: '8x3min',
        stats: {
          distanceKm: 10.1,
          movingTimeSeconds: 3090,
          averagePaceSecondsPerKm: 306,
          averageHeartRateBpm: 147,
          elevationGainMeters: 25,
          efficiencyFactor: 1.334,
          hrDriftPct: 3.8,
        },
        points: [point(0.5, 150, [300, 240, 150, 172]), point(1, 300, [300, 250, 152, 174])],
        laps: [lap({ endSeconds: 300, durationSeconds: 300, paceSecondsPerKm: 300 })],
      }),
    ],
    // A 4-minute rep each; the later one has a gap before its second rep.
    intervals: [
      {
        points: [point(0.5, 120, [240, 285, 165, 178]), point(1, 240, [238, 286, 168, 179])],
        laps: [lap({ endSeconds: 240, durationSeconds: 240 })],
      },
      {
        points: [
          point(0.5, 120, [236, 290, 163, 180]),
          point(0.8, 200, [null, null, null, null]),
          point(1, 240, [235, 291, 164, 181]),
        ],
        laps: [lap({ endSeconds: 120, endKm: 0.5, durationSeconds: 120 })],
      },
    ],
    intervalsUnavailable: null,
    table: PIECES,
    ...overrides,
  };
}

/** Two runs that can't be shown as intervals, compared per kilometre. */
export function kmComparison(
  overrides: Partial<WorkoutCompareResponse> = {},
): WorkoutCompareResponse {
  return comparison({
    intervals: null,
    intervalsUnavailable: { reason: 'notBothWorkouts', runId: null },
    table: { ...PIECES, mode: 'km', pieceMinutes: null, piecesRunId: null },
    ...overrides,
  });
}
