import { DraftPace, DraftWeek, PlanIssue } from '../../core/api/plan-builder.models';
import { DayOfWeek, TargetPace } from '../../core/api/training-plan.models';
import { Person } from '../../core/person/person.store';
import { formatPace } from '../../shared/format/pace';

// The plan builder's draft as plain data (feature 027). Shaping and labels only: every number is worked out by
// the backend.

export const DEFAULT_WEEKS = 16;
export const MAX_WEEKS = 30;
export const PREVIEW_DEBOUNCE_MS = 300;

export const DAYS: readonly { key: DayOfWeek; short: string; long: string }[] = [
  { key: 'MONDAY', short: 'Mon', long: 'Monday' },
  { key: 'TUESDAY', short: 'Tue', long: 'Tuesday' },
  { key: 'WEDNESDAY', short: 'Wed', long: 'Wednesday' },
  { key: 'THURSDAY', short: 'Thu', long: 'Thursday' },
  { key: 'FRIDAY', short: 'Fri', long: 'Friday' },
  { key: 'SATURDAY', short: 'Sat', long: 'Saturday' },
  { key: 'SUNDAY', short: 'Sun', long: 'Sunday' },
];

export function emptyWeek(): DraftWeek {
  return { days: DAYS.map(() => ({ note: '', am: null, pm: null })) };
}

export function weekHasEntries(week: DraftWeek): boolean {
  return week.days.some((day) => day.am !== null || day.pm !== null || day.note.trim() !== '');
}

/** Anchored at the race week: weeks are added or removed at the week-1 end (AC3.3). */
export function resizeWeeks(weeks: DraftWeek[], count: number): DraftWeek[] {
  return count >= weeks.length
    ? [...Array.from({ length: count - weeks.length }, emptyWeek), ...weeks]
    : weeks.slice(weeks.length - count);
}

/** Whether shrinking to `count` weeks would drop a week with entries (AC3.4). */
export function removedHaveEntries(weeks: DraftWeek[], count: number): boolean {
  return weeks.slice(0, Math.max(0, weeks.length - count)).some(weekHasEntries);
}

/** Week `index` (0-based) becomes a deep copy of the week before it (AC4.2). */
export function copyPreviousWeek(weeks: DraftWeek[], index: number): DraftWeek[] {
  return weeks.map((week, i) => (i === index ? structuredClone(weeks[index - 1]) : week));
}

/** One row per current plan pace, plus blank Easy and HM rows when the plan has none (AC9.1–AC9.3). */
export function initialPaces(targetPaces: TargetPace[]): DraftPace[] {
  const text = (seconds: number | null) => (seconds === null ? '' : formatPace(seconds));
  const rows: DraftPace[] = targetPaces.map((pace) => {
    const isRange = pace.minSecondsPerKm !== null && pace.maxSecondsPerKm !== null;
    return {
      label: pace.label,
      isRange,
      target: text(pace.targetSecondsPerKm),
      min: isRange ? text(pace.minSecondsPerKm) : '',
      max: isRange ? text(pace.maxSecondsPerKm) : '',
    };
  });
  const has = (key: string) => targetPaces.some((pace) => pace.key === key);
  const blank = (label: string, isRange: boolean): DraftPace => ({
    label,
    isRange,
    target: '',
    min: '',
    max: '',
  });
  return [
    ...rows,
    ...(has('easy') ? [] : [blank('Easy', false)]),
    ...(has('hm') ? [] : [blank('HM', true)]),
  ];
}

/** `index` is 0-based; the last week is the race week. */
export function weekHeading(index: number, count: number): string {
  return index === count - 1 ? 'Race week' : `Week ${index + 1}`;
}

/** "Week 3 · Tue AM: ", "HM pace: ", or "" for a plan issue (AC6.6). */
export function issueLocation(issue: PlanIssue, count: number): string {
  if (issue.week !== null && issue.day !== null && issue.slot !== null) {
    const day = DAYS.find((d) => d.key === issue.day)?.short ?? '';
    return `${weekHeading(issue.week - 1, count)} · ${day} ${issue.slot.toUpperCase()}: `;
  }
  return issue.pace === null ? '' : `${issue.pace} pace: `;
}

/** The `.env` variable that holds this person's plan start date. */
export function startDateVariable(person: Person): string {
  return person === 'marina' ? 'MARINA_TRAINING_PLAN_START_DATE' : 'TRAINING_PLAN_START_DATE';
}
