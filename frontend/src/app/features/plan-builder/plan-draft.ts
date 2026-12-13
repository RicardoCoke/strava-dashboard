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

export const TYPICAL_WEEK = 'Typical week';
export const RACE_WEEK = 'Race week';

/** Week 1 … Week N-1: null follows the typical week, a DraftWeek is a "Changed" week with its own entries (029). */
export type WeekOverrides = readonly (DraftWeek | null)[];

export function emptyWeek(): DraftWeek {
  return { days: DAYS.map(() => ({ note: '', am: null, pm: null })) };
}

/** The N weeks sent for preview: each Changed week or the typical week, then the race week (029 AC10.1). */
export function fillWeeks(
  typical: DraftWeek,
  overrides: WeekOverrides,
  race: DraftWeek,
): DraftWeek[] {
  return [...overrides.map((week) => week ?? typical), race];
}

/** Anchored at the race week (`count` includes it): weeks are added or removed at the Week 1 end (029 AC9.1). */
export function resizeOverrides(overrides: WeekOverrides, count: number): (DraftWeek | null)[] {
  const training = count - 1;
  return training >= overrides.length
    ? [...Array.from({ length: training - overrides.length }, () => null), ...overrides]
    : overrides.slice(overrides.length - training);
}

/** Whether shrinking to `count` weeks would drop a Changed week (029 AC9.2). */
export function removedHaveChanges(overrides: WeekOverrides, count: number): boolean {
  return overrides.slice(0, Math.max(0, overrides.length - (count - 1))).some((w) => w !== null);
}

/** Week `index` (0-based, ≥ 1) becomes a Changed deep copy of the week shown before it (029 AC6.2). */
export function copyPreviousWeek(
  overrides: WeekOverrides,
  typical: DraftWeek,
  index: number,
): (DraftWeek | null)[] {
  const copy = structuredClone(overrides[index - 1] ?? typical);
  return overrides.map((week, i) => (i === index ? copy : week));
}

/** A slot issue in a week that follows the typical week (never the race week, which has no override). */
function inTypicalWeek(issue: PlanIssue, overrides: WeekOverrides): boolean {
  return (
    issue.week !== null &&
    issue.day !== null &&
    issue.slot !== null &&
    overrides[issue.week - 1] === null
  );
}

/** The slot issues of weeks that follow the typical week, once per day, slot and message (029 AC7.5). */
export function typicalIssues(issues: PlanIssue[], overrides: WeekOverrides): PlanIssue[] {
  const seen = new Set<string>();
  return issues.filter((issue) => {
    const key = `${issue.day} ${issue.slot} ${issue.message}`;
    if (!inTypicalWeek(issue, overrides) || seen.has(key)) {
      return false;
    }
    seen.add(key);
    return true;
  });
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
  return index === count - 1 ? RACE_WEEK : `Week ${index + 1}`;
}

/** "Typical week · Tue AM: ", "Week 3 · Tue AM: ", "HM pace: ", or "" for a plan issue (029 AC7.4). */
export function issueLocation(issue: PlanIssue, overrides: WeekOverrides): string {
  if (issue.week !== null && issue.day !== null && issue.slot !== null) {
    const day = DAYS.find((d) => d.key === issue.day)?.short ?? '';
    const week = inTypicalWeek(issue, overrides)
      ? TYPICAL_WEEK
      : weekHeading(issue.week - 1, overrides.length + 1);
    return `${week} · ${day} ${issue.slot.toUpperCase()}: `;
  }
  return issue.pace === null ? '' : `${issue.pace} pace: `;
}

/** The `.env` variable that holds this person's plan start date. */
export function startDateVariable(person: Person): string {
  return person === 'marina' ? 'MARINA_TRAINING_PLAN_START_DATE' : 'TRAINING_PLAN_START_DATE';
}
