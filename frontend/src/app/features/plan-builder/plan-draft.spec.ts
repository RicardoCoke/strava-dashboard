import { DraftWeek } from '../../core/api/plan-builder.models';
import { trainingPlan } from '../../testing/training-plan-fixtures';
import {
  copyPreviousWeek,
  emptyWeek,
  fillWeeks,
  initialPaces,
  issueLocation,
  removedHaveChanges,
  resizeOverrides,
  startDateVariable,
  typicalIssues,
  weekHeading,
} from './plan-draft';

/** An empty week with a note on Monday, so weeks can be told apart. */
function noted(note: string): DraftWeek {
  const week = emptyWeek();
  week.days[0] = { ...week.days[0], note };
  return week;
}

describe('plan-draft', () => {
  it('R3 - week headings', () => {
    expect([0, 1, 2].map((i) => weekHeading(i, 3))).toEqual(['Week 1', 'Week 2', 'Race week']);
    expect(weekHeading(0, 1)).toBe('Race week');
  });

  it('R3 - a new week is all rest with empty notes', () => {
    const week = emptyWeek();
    expect(week.days.length).toBe(7);
    expect(week.days.every((day) => day.am === null && day.pm === null && day.note === '')).toBe(
      true,
    );
  });

  it('029 R10 - fill weeks uses changed weeks, else the typical week, then race week', () => {
    const typical = noted('typical');
    const changed = noted('changed');
    const race = noted('race');
    const weeks = fillWeeks(typical, [null, changed, null], race);
    expect(weeks.map((w) => w.days[0].note)).toEqual(['typical', 'changed', 'typical', 'race']);
    expect(fillWeeks(typical, [], race)).toEqual([race]);
  });

  it('029 R9 - resizing adds unchanged weeks and removes from week 1', () => {
    const b = noted('b');
    const overrides = [noted('a'), null, b];
    expect(resizeOverrides(overrides, 6)).toEqual([null, null, ...overrides]);
    expect(resizeOverrides(overrides, 3)).toEqual([null, b]);
    expect(resizeOverrides(overrides, 1)).toEqual([]);
    expect(removedHaveChanges(overrides, 3)).toBe(true);
    expect(removedHaveChanges([null, null, b], 3)).toBe(false);
    expect(removedHaveChanges(overrides, 4)).toBe(false);
    expect(removedHaveChanges(overrides, 6)).toBe(false);
  });

  it('029 R6 - copy previous week copies the shown week deeply', () => {
    const typical = emptyWeek();
    typical.days[2] = {
      note: 'x',
      am: { type: 'easy', km: null, minutes: 50, wuCdMinutes: null, reps: null, repMinutes: null },
      pm: null,
    };
    const fromTypical = copyPreviousWeek([null, null, null], typical, 1);
    expect(fromTypical).toEqual([null, typical, null]);
    expect(fromTypical[1]).not.toBe(typical);
    expect(fromTypical[1]?.days[2].am).not.toBe(typical.days[2].am);
    const changed = noted('changed');
    const fromChanged = copyPreviousWeek([changed, null], typical, 1);
    expect(fromChanged[1]).toEqual(changed);
    expect(fromChanged[1]).not.toBe(changed);
    expect(fromChanged[0]).toBe(changed);
  });

  it("029 R7 - typical issues are the unchanged weeks' slot issues once", () => {
    const issue = (week: number, message = 'Enter km or minutes.') => ({
      week,
      day: 'TUESDAY' as const,
      slot: 'am' as const,
      pace: null,
      message,
    });
    const plan = { week: null, day: null, slot: null, pace: null, message: 'Enter the race date.' };
    const overrides = [null, noted('changed'), null];
    const issues = [plan, issue(1), issue(2), issue(3), issue(3, 'other'), issue(4)];
    expect(typicalIssues(issues, overrides)).toEqual([issue(1), issue(3, 'other')]);
    expect(typicalIssues(issues, [noted('a'), noted('b'), noted('c')])).toEqual([]);
  });

  it('R9 - paces prefilled from the current plan, missing easy and hm rows added blank', () => {
    expect(initialPaces(trainingPlan().targetPaces)).toEqual([
      { label: 'Easy', isRange: false, target: '5:38', min: '', max: '' },
      { label: '15K', isRange: true, target: '4:05', min: '4:00', max: '4:10' },
      { label: '30K', isRange: true, target: '', min: '4:15', max: '4:22' },
      { label: 'HM', isRange: true, target: '', min: '', max: '' },
    ]);
    expect(initialPaces([])).toEqual([
      { label: 'Easy', isRange: false, target: '', min: '', max: '' },
      { label: 'HM', isRange: true, target: '', min: '', max: '' },
    ]);
  });

  it('029 R7 - issue locations name the typical week', () => {
    const slot = {
      week: 3,
      day: 'TUESDAY' as const,
      slot: 'am' as const,
      pace: null,
      message: 'm',
    };
    const overrides = [null, null, noted('changed')];
    expect(issueLocation(slot, overrides)).toBe('Week 3 · Tue AM: ');
    expect(issueLocation({ ...slot, week: 1 }, overrides)).toBe('Typical week · Tue AM: ');
    expect(issueLocation({ ...slot, week: 4, day: 'SUNDAY', slot: 'pm' }, overrides)).toBe(
      'Race week · Sun PM: ',
    );
    const pace = { week: null, day: null, slot: null, pace: 'HM', message: 'm' };
    expect(issueLocation(pace, overrides)).toBe('HM pace: ');
    expect(issueLocation({ ...pace, pace: null }, overrides)).toBe('');
  });

  it('R13 - env line names the person variable', () => {
    expect(startDateVariable('ricardo')).toBe('TRAINING_PLAN_START_DATE');
    expect(startDateVariable('marina')).toBe('MARINA_TRAINING_PLAN_START_DATE');
  });
});
