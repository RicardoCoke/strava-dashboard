import { WeightDay, WeightRange, WeightWeek } from '../../core/api/weight.models';
import { formatDayMonth } from '../../shared/format/dates';
import { formatOneDecimal, formatSignedOneDecimal } from '../../shared/format/numbers';
import { Tone, toneForChange } from '../../shared/format/tone';

export const WEIGHT_RANGES: readonly { range: WeightRange; label: string }[] = [
  { range: 7, label: '1 week' },
  { range: 30, label: '30 days' },
  { range: 60, label: '60 days' },
  { range: 90, label: '90 days' },
];

export interface WeekRow {
  key: string;
  label: string;
  average: string;
  change: string | null;
  tone: Tone | null;
  inProgress: boolean;
}

/** "7 Dec – 13 Dec", "82.4 kg", "-0.5": lower is green (better), higher red (worse); no change means no colour. */
export function weekRows(weeks: WeightWeek[]): WeekRow[] {
  return weeks.map((week) => ({
    key: week.weekStart,
    label: `${formatDayMonth(week.weekStart)} – ${formatDayMonth(week.weekEnd)}`,
    average: week.averageKg === null ? 'no weigh-ins' : `${formatOneDecimal(week.averageKg)} kg`,
    change: week.changeKg === null ? null : formatSignedOneDecimal(week.changeKg),
    tone: week.changeKg === null ? null : toneForChange(week.changeKg),
    inProgress: week.inProgress,
  }));
}

export function emptyText(range: WeightRange): string {
  return `No weigh-ins in the last ${range} days.`;
}

export function isEmpty(days: WeightDay[]): boolean {
  return days.every((day) => day.weightKg === null);
}
