import { DraftWeek } from '../../core/api/plan-builder.models';
import { trainingPlan } from '../../testing/training-plan-fixtures';
import {
  copyPreviousWeek,
  emptyWeek,
  initialPaces,
  issueLocation,
  removedHaveEntries,
  resizeWeeks,
  startDateVariable,
  weekHasEntries,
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
    expect(weekHasEntries(week)).toBe(false);
    expect(weekHasEntries(noted('hilly'))).toBe(true);
    expect(weekHasEntries(noted('  '))).toBe(false);
  });

  it('R3 - resizing keeps the race week', () => {
    const weeks = [noted('a'), noted('b'), noted('race')];
    const grown = resizeWeeks(weeks, 5);
    expect(grown.map((w) => w.days[0].note)).toEqual(['', '', 'a', 'b', 'race']);
    const shrunk = resizeWeeks(weeks, 1);
    expect(shrunk.map((w) => w.days[0].note)).toEqual(['race']);
  });

  it('R3 - removing weeks with entries is detected', () => {
    const weeks = [emptyWeek(), noted('b'), noted('race')];
    expect(removedHaveEntries(weeks, 2)).toBe(false);
    expect(removedHaveEntries(weeks, 1)).toBe(true);
    expect(removedHaveEntries(weeks, 5)).toBe(false);
  });

  it('R4 - copy previous week is a deep copy', () => {
    const week = emptyWeek();
    week.days[2] = {
      note: 'x',
      am: { type: 'easy', km: null, minutes: 50, wuCdMinutes: null, reps: null, repMinutes: null },
      pm: null,
    };
    const weeks = copyPreviousWeek([week, emptyWeek()], 1);
    expect(weeks[1]).toEqual(week);
    expect(weeks[1]).not.toBe(week);
    expect(weeks[1].days[2].am).not.toBe(week.days[2].am);
    expect(weeks[0]).toBe(week);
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

  it('R6 - issue locations', () => {
    const slot = {
      week: 3,
      day: 'TUESDAY' as const,
      slot: 'am' as const,
      pace: null,
      message: 'm',
    };
    expect(issueLocation(slot, 16)).toBe('Week 3 · Tue AM: ');
    expect(issueLocation({ ...slot, week: 16, day: 'SUNDAY', slot: 'pm' }, 16)).toBe(
      'Race week · Sun PM: ',
    );
    expect(issueLocation({ week: null, day: null, slot: null, pace: 'HM', message: 'm' }, 16)).toBe(
      'HM pace: ',
    );
    expect(issueLocation({ week: null, day: null, slot: null, pace: null, message: 'm' }, 16)).toBe(
      '',
    );
  });

  it('R13 - env line names the person variable', () => {
    expect(startDateVariable('ricardo')).toBe('TRAINING_PLAN_START_DATE');
    expect(startDateVariable('marina')).toBe('MARINA_TRAINING_PLAN_START_DATE');
  });
});
