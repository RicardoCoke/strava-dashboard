import { TestBed } from '@angular/core/testing';
import { HeartRateZones } from '../core/api/heart-rate-zones.models';
import {
  HrRunType,
  PaceTypeComparison,
  RunningDashboardResponse,
  WeekComparison,
  WeekTotal,
} from '../core/api/running-dashboard.models';
import { ChartComponent } from '../shared/chart/chart';

// Invented data for frontend tests.

/** ECharts can't render in jsdom, so specs swap the chart wrapper for an inert element. */
export function stubCharts(): void {
  TestBed.overrideComponent(ChartComponent, {
    set: { imports: [], template: '<div class="chart-stub" [attr.aria-label]="label()"></div>' },
  });
}

export function week(overrides: Partial<WeekTotal> = {}): WeekTotal {
  return {
    weekStart: '2026-08-31',
    weekEnd: '2026-09-06',
    label: '31 Aug',
    distanceKm: 32.4,
    runCount: 4,
    isCurrentWeek: false,
    zoneSplit: {
      zoneKm: [25.9, 0, 4.9, 0, 0, 1.6, 0],
      noHrKm: 0,
      zonePercents: [80, 0, 15, 0, 0, 5, 0],
      noHrPercent: 0,
    },
    ...overrides,
  };
}

/** Feature 035: the seven zones for LTHR 175. */
export const LTHR_175_ZONES: HeartRateZones = {
  lthrBpm: 175,
  label:
    'Zones from LTHR 175 bpm: Z1 Recovery 0–146 · Z2 Aerobic 147–155 · Z3 Tempo 156–164 · Z4 SubThreshold 165–173 · Z5 SuperThreshold 174–178 · Z6 Aerobic Capacity 179–183 · Z7 Anaerobic 184+',
  zones: [
    { name: 'Recovery', percentRange: '0–84%', bpmRange: '0–146' },
    { name: 'Aerobic', percentRange: '84–89%', bpmRange: '147–155' },
    { name: 'Tempo', percentRange: '90–94%', bpmRange: '156–164' },
    { name: 'SubThreshold', percentRange: '95–99%', bpmRange: '165–173' },
    { name: 'SuperThreshold', percentRange: '100–102%', bpmRange: '174–178' },
    { name: 'Aerobic Capacity', percentRange: '103–105%', bpmRange: '179–183' },
    { name: 'Anaerobic', percentRange: '106%+', bpmRange: '184+' },
  ],
};

export function hrType(overrides: Partial<HrRunType> = {}): HrRunType {
  return {
    typeKey: 'easy',
    label: 'Easy runs',
    kind: 'easy',
    runCount: 3,
    runsWithoutHeartRate: 0,
    hasEnoughData: true,
    points: [
      {
        date: '2026-06-01',
        averageHeartRateBpm: 150,
        distanceKm: 8.2,
        treadmill: false,
        rising: false,
      },
      {
        date: '2026-07-01',
        averageHeartRateBpm: 146,
        distanceKm: 8.0,
        treadmill: true,
        rising: false,
      },
      {
        date: '2026-08-01',
        averageHeartRateBpm: 142,
        distanceKm: 8.4,
        treadmill: false,
        rising: false,
      },
    ],
    trend: {
      startDate: '2026-06-01',
      startBpm: 150,
      endDate: '2026-08-01',
      endBpm: 142,
      changeBpm: -8,
    },
    ...overrides,
  };
}

/** Feature 006: a "Long runs" entry; the second point is a treadmill run. */
export function longHrType(overrides: Partial<HrRunType> = {}): HrRunType {
  return hrType({
    typeKey: 'long',
    label: 'Long runs',
    kind: 'long',
    runCount: 5,
    points: hrType().points.map((point, i) => ({ ...point, distanceKm: [21.1, 24.0, 32.0][i] })),
    ...overrides,
  });
}

export function paceType(overrides: Partial<PaceTypeComparison> = {}): PaceTypeComparison {
  return {
    typeKey: '5x6min',
    label: '5x6min',
    runCount: 5,
    points: [
      { date: '2026-09-05', repPaceSecondsPerKm: 262, treadmill: false },
      { date: '2026-09-12', repPaceSecondsPerKm: 259, treadmill: true },
      { date: '2026-09-20', repPaceSecondsPerKm: 259, treadmill: false },
      { date: '2026-10-05', repPaceSecondsPerKm: 254, treadmill: false },
      { date: '2026-10-20', repPaceSecondsPerKm: 252, treadmill: true },
    ],
    current: { averageRepPaceSecondsPerKm: 253, runCount: 2 },
    previous: { averageRepPaceSecondsPerKm: 260, runCount: 3 },
    changeSecondsPerKm: -7,
    runsWithoutPace: 0,
    hasEnoughData: true,
    ...overrides,
  };
}

export function dashboard(
  overrides: Partial<RunningDashboardResponse> = {},
): RunningDashboardResponse {
  return {
    weeklyDistance: {
      weeks: [
        week(),
        week({
          weekStart: '2026-10-26',
          weekEnd: '2026-11-01',
          label: '26 Oct',
          isCurrentWeek: true,
        }),
      ],
      zones: LTHR_175_ZONES,
    },
    heartRateTrend: {
      windowStart: '2026-05-29',
      windowEnd: '2026-10-29',
      minRunsForComparison: 3,
      types: [hrType()],
    },
    workoutPaceComparison: {
      windowStart: '2026-05-29',
      windowEnd: '2026-10-29',
      currentWindow: { start: '2026-09-30', end: '2026-10-29' },
      previousWindow: { start: '2026-08-31', end: '2026-09-29' },
      types: [paceType()],
    },
    weekComparison: weekComparison(),
    ...overrides,
  };
}

/** Feature 007: last week 29.0 km, easy HR 141.0 → 138.9 bpm, 5x6min 4:13 → 4x8min 4:08 /km. */
export function weekComparison(overrides: Partial<WeekComparison> = {}): WeekComparison {
  return {
    thisWeek: { start: '2026-10-26', end: '2026-11-01' },
    lastWeek: { start: '2026-10-19', end: '2026-10-25' },
    distance: { thisWeekKm: 32.4, lastWeekKm: 29.0, differenceKm: 3.4 },
    easyHeartRate: {
      thisWeek: { averageHeartRateBpm: 138.9, runCount: 2 },
      lastWeek: { averageHeartRateBpm: 141.0, runCount: 2 },
      changeBpm: -2.1,
      missingIn: null,
    },
    workoutPace: {
      thisWeek: { averageRepPaceSecondsPerKm: 248, runCount: 1, typeLabels: ['4x8min'] },
      lastWeek: { averageRepPaceSecondsPerKm: 253, runCount: 1, typeLabels: ['5x6min'] },
      changeSecondsPerKm: -5,
      missingIn: null,
    },
    ...overrides,
  };
}

export function emptyDashboard(): RunningDashboardResponse {
  const base = dashboard();
  return {
    ...base,
    weeklyDistance: {
      ...base.weeklyDistance,
      weeks: base.weeklyDistance.weeks.map((w) => ({ ...w, runCount: 0, distanceKm: 0 })),
    },
    heartRateTrend: { ...base.heartRateTrend, types: [] },
    workoutPaceComparison: { ...base.workoutPaceComparison, types: [] },
  };
}
