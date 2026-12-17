import { formatDate } from '@angular/common';
import { HeartRateZones } from '../../core/api/heart-rate-zones.models';
import {
  CoarseReason,
  CompareCell,
  CompareFilter,
  CompareRow,
  CompareRunItem,
  LapBlock,
  WorkoutCompareResponse,
} from '../../core/api/workout-compare.models';
import { formatDayMonth, formatShortDate } from '../../shared/format/dates';
import { formatRaceTime } from '../../shared/format/duration';
import {
  formatOneDecimal,
  formatSignedOneDecimal,
  formatTwoDecimals,
} from '../../shared/format/numbers';
import { formatPace, formatPaceChange } from '../../shared/format/pace';

// Pure text for the Compare page (features 025 and 035). Run names are never put into chart HTML; the page interpolates them.

export const PIECES_CAVEAT =
  'Pieces are cut from the longer reps. Longer reps are usually run a little slower, and heart rate keeps rising ' +
  'through each rep, so pieces tend to look slower with a higher heart rate. This shows whether you held short-rep ' +
  "pace inside the longer reps, not purely whether you're fitter.";

export const DRIFT_FOOTNOTE =
  'HR drift needs at least 60 minutes of detailed pace and heart-rate data.';

const NONE = '—';

/** "Earlier · 10 Nov" and "Later · 24 Nov". */
export function runLabels({ runs: [earlier, later] }: WorkoutCompareResponse): [string, string] {
  return [`Earlier · ${formatDayMonth(earlier.date)}`, `Later · ${formatDayMonth(later.date)}`];
}

function labelOf(data: WorkoutCompareResponse, id: number | null): string {
  const [earlier, later] = runLabels(data);
  return id === data.runs[0].id ? earlier : later;
}

export function typeLabel(typeKey: string): string {
  return typeKey === 'easy' ? 'Easy' : typeKey === 'long' ? 'Long' : typeKey;
}

function paceText(secondsPerKm: number | null): string {
  return `${secondsPerKm === null ? NONE : formatPace(secondsPerKm)} /km`;
}

/** "Tue 24 Nov · 8x3min · 10.1 km · 5:06 /km". */
export function listRowText(run: CompareRunItem): string {
  const distance = `${formatOneDecimal(run.distanceKm)} km`;
  return `${formatShortDate(run.date)} · ${typeLabel(run.typeKey)} · ${distance} · ${paceText(run.averagePaceSecondsPerKm)}`;
}

const EMPTY_LIST: Record<CompareFilter, string> = {
  all: 'No runs yet.',
  workouts: 'No workouts yet.',
  long: 'No long runs yet.',
  easy: 'No easy runs yet.',
};

export function emptyListText(filter: CompareFilter): string {
  return EMPTY_LIST[filter];
}

export function promptText(selected: number): string {
  return selected === 0 ? 'Pick two runs to compare.' : 'Pick one more run to compare.';
}

const COARSE_TEXT: Record<CoarseReason, (label: string, time: string) => string> = {
  beforeGarmin: (label) => `the ${label} run was synced from Strava, which kept no detailed data.`,
  noDetailFile: (label) => `Garmin Connect has no detailed data for the ${label} run.`,
  callLimit: (_, time) => `the Garmin Connect call limit is used up. Try again ${time}.`,
  rateLimited: (_, time) => `Garmin Connect is limiting requests. Try again ${time}.`,
  garminUnavailable: () => "couldn't reach Garmin Connect.",
  notConfigured: () => "Garmin Connect isn't set up for this person.",
};

/** Why both runs are drawn from per-km splits, or null when the chart has second-by-second data. */
export function coarseNote(data: WorkoutCompareResponse): string | null {
  const coarse = data.coarse;
  if (coarse === null) {
    return null;
  }
  const time = coarse.retryAfter
    ? `after ${formatDate(coarse.retryAfter, 'HH:mm', 'en-US')}`
    : 'later';
  const reason = COARSE_TEXT[coarse.reason](labelOf(data, coarse.runId), time);
  return `Showing per-km splits, which are coarser than second-by-second data: ${reason}`;
}

/** Both runs without points: the chart is replaced by a note. */
export function hasNoPoints(data: WorkoutCompareResponse): boolean {
  return data.runs.every((run) => run.points.length === 0);
}

/** A note when exactly one run has no points; the chart still shows the other. */
export function missingPointsNote(data: WorkoutCompareResponse): string | null {
  const missing = data.runs.filter((run) => run.points.length === 0);
  return missing.length === 1
    ? `No per-km data for the ${labelOf(data, missing[0].id)} run.`
    : null;
}

/** One text per run, [earlier, later]. */
export interface StatsRow {
  label: string;
  values: string[];
}

function orNone<T>(value: T | null, format: (value: T) => string): string {
  return value === null ? NONE : format(value);
}

const STATS: { label: string; text: (run: WorkoutCompareResponse['runs'][number]) => string }[] = [
  { label: 'Distance', text: (run) => `${formatOneDecimal(run.stats.distanceKm)} km` },
  { label: 'Moving time', text: (run) => orNone(run.stats.movingTimeSeconds, formatRaceTime) },
  { label: 'Avg pace', text: (run) => orNone(run.stats.averagePaceSecondsPerKm, paceText) },
  { label: 'Avg HR', text: (run) => orNone(run.stats.averageHeartRateBpm, (bpm) => `${bpm} bpm`) },
  {
    label: 'Elevation gain',
    text: (run) => orNone(run.stats.elevationGainMeters, (m) => `${m} m`),
  },
  {
    label: 'Efficiency factor',
    text: (run) => orNone(run.stats.efficiencyFactor, formatTwoDecimals),
  },
  {
    label: 'HR drift',
    text: (run) => orNone(run.stats.hrDriftPct, (pct) => `${formatSignedOneDecimal(pct)}%`),
  },
];

export function statsRows(data: WorkoutCompareResponse): StatsRow[] {
  return STATS.map(({ label, text }) => ({
    label,
    values: data.runs.map(text),
  }));
}

export function showDriftFootnote(data: WorkoutCompareResponse): boolean {
  return data.runs.some((run) => run.stats.hrDriftPct === null);
}

export interface ColumnHeader {
  label: string;
  detail: string;
}

/** Stats columns: the run label, then its name (plain text, interpolated by the page). */
export function statsHeaders(data: WorkoutCompareResponse): ColumnHeader[] {
  const labels = runLabels(data);
  return data.runs.map((run, i) => ({ label: labels[i], detail: run.name }));
}

/** The run's reps, e.g. "the 5x6min reps in the Earlier · 10 Nov run". */
function repsOf(data: WorkoutCompareResponse, runId: number | null): string {
  const run = data.runs.find(({ id }) => id === runId);
  return `the ${run?.typeKey ?? ''} reps in the ${labelOf(data, runId)} run`;
}

/** Why "Intervals only" can't be chosen, or null when it can. */
export function viewNote(data: WorkoutCompareResponse): string | null {
  const unavailable = data.intervalsUnavailable;
  if (!unavailable) {
    return null;
  }
  switch (unavailable.reason) {
    case 'notBothWorkouts':
      return 'Intervals only needs two interval workouts.';
    case 'noDetailedData':
      return 'Intervals only needs second-by-second data for both runs.';
    case 'repsNotFound':
      return `Couldn't find ${repsOf(data, unavailable.runId)}.`;
  }
}

export function tableTitle(data: WorkoutCompareResponse): string {
  return data.table.mode === 'km' ? 'Kilometres' : 'Reps';
}

/** Two interval workouts compared per kilometre: why not per rep. Null in every other case. */
export function tableNote(data: WorkoutCompareResponse): string | null {
  const unavailable = data.intervalsUnavailable;
  if (data.table.mode !== 'km' || !unavailable || unavailable.reason === 'notBothWorkouts') {
    return null;
  }
  return unavailable.reason === 'repsNotFound'
    ? `Showing kilometres: couldn't find ${repsOf(data, unavailable.runId)}.`
    : "Showing kilometres: these reps can't be compared without second-by-second data.";
}

/** Table columns: the run label, then its type, marked when it is the one cut into pieces. */
export function tableHeaders(data: WorkoutCompareResponse): ColumnHeader[] {
  const labels = runLabels(data);
  const { mode, piecesRunId, pieceMinutes } = data.table;
  return data.runs.map((run, i) => {
    const cut = mode === 'pieces' && piecesRunId === run.id ? ` as ${pieceMinutes}-min pieces` : '';
    return { label: labels[i], detail: `${typeLabel(run.typeKey)}${cut}` };
  });
}

/** Each cell is a stack of lines: one list per run, [earlier, later], then the differences. */
export interface TableRow {
  number: string;
  values: string[][];
  difference: string[];
}

function present(lines: (string | null)[]): string[] {
  return lines.filter((line) => line !== null);
}

/** "165" with its unit, or null to leave the line out. */
function withUnit(value: number | null, unit: string): string | null {
  return value === null ? null : `${value} ${unit}`;
}

function cellLines(cell: CompareCell | null): string[] {
  const lines = cell
    ? present([
        cell.paceSecondsPerKm === null ? null : paceText(cell.paceSecondsPerKm),
        withUnit(cell.heartRateBpm, 'bpm'),
        withUnit(cell.powerWatts, 'W'),
        withUnit(cell.cadenceSpm, 'spm'),
      ])
    : [];
  return lines.length > 0 ? lines : [NONE];
}

/** −3 → "−3 bpm" (U+2212 minus), 5 → "+5 bpm", 0 → "0 bpm". */
function changeText(change: number | null, unit: string): string | null {
  if (change === null) {
    return null;
  }
  const sign = change < 0 ? '−' : change > 0 ? '+' : '';
  return `${sign}${Math.abs(change)} ${unit}`;
}

function differenceLines(row: CompareRow): string[] {
  return present([
    row.paceDiffSecondsPerKm === null ? null : formatPaceChange(row.paceDiffSecondsPerKm),
    changeText(row.heartRateDiffBpm, 'bpm'),
    changeText(row.powerDiffWatts, 'W'),
    changeText(row.cadenceDiffSpm, 'spm'),
  ]);
}

/** "All" first, then rep, piece or kilometre 1…n. */
export function tableRows(data: WorkoutCompareResponse): TableRow[] {
  const { average, rows } = data.table;
  const row = (number: string, r: CompareRow): TableRow => ({
    number,
    values: [cellLines(r.earlier), cellLines(r.later)],
    difference: differenceLines(r),
  });
  return [...(average ? [row('All', average)] : []), ...rows.map((r, i) => row(String(i + 1), r))];
}

export interface LapText {
  time: string;
  pace: string | null;
  heartRate: string | null;
  power: string | null;
  zone: number | null;
  percent: string | null;
}

/** The text on a lap card: "6:00", "4:10", "165", "285 W", zone 4 and "94%". */
export function lapText(lap: LapBlock): LapText {
  return {
    time: formatRaceTime(lap.durationSeconds),
    pace: lap.paceSecondsPerKm === null ? null : formatPace(lap.paceSecondsPerKm),
    heartRate: lap.heartRateBpm === null ? null : String(lap.heartRateBpm),
    power: withUnit(lap.powerWatts, 'W'),
    zone: lap.zone,
    percent: lap.lthrPercent === null ? null : `${lap.lthrPercent}%`,
  };
}

/** "6:00 · 4:10 /km · 285 W · 165 bpm · Z4 SubThreshold · 94% of LTHR". */
export function lapTitle(lap: LapBlock, zones: HeartRateZones | null): string {
  return present([
    formatRaceTime(lap.durationSeconds),
    lap.paceSecondsPerKm === null ? null : paceText(lap.paceSecondsPerKm),
    withUnit(lap.powerWatts, 'W'),
    withUnit(lap.heartRateBpm, 'bpm'),
    lap.zone === null ? null : `Z${lap.zone} ${zones?.zones[lap.zone - 1].name ?? ''}`,
    lap.lthrPercent === null ? null : `${lap.lthrPercent}% of LTHR`,
  ]).join(' · ');
}
