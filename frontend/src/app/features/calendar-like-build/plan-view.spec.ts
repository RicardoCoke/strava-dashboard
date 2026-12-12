import { planDay, planWeek, trainingPlan } from '../../testing/training-plan-fixtures';
import { isTrainingPlanResponse, weekRows } from './plan-view';

describe('weekRows (019)', () => {
  const withoutSplit = planWeek(1, {
    easyPercent: 0,
    subtPercent: 0,
    days: [planDay({ date: '2026-11-20', session: 'LT 13-14 km', totalMinutes: 0 })],
  });

  it('R9 - no split text and no minutes for a week without split', () => {
    const [row] = weekRows([withoutSplit], [], 'marina');
    expect(row.splitText).toBeNull();
    expect(row.days[0].minutesText).toBeNull();
    expect(row.days[0].kmText).toContain('km');
  });

  it('R9 - marina has no pinned workouts', () => {
    const [row] = weekRows([withoutSplit], [], 'marina');
    expect(row.days[0].sessionParts).toEqual([['LT 13-14 km']]);
    expect(row.days[0].isKeyWorkout).toBe(false);
  });

  it('R9 - ricardo keeps pinned workouts with the plan text', () => {
    const week = planWeek(1, {
      days: [planDay({ date: '2026-11-19', session: "5x20' subT", totalMinutes: 50 })],
    });
    const [row] = weekRows([week]);
    expect(row.days[0].sessionParts).toEqual([["5x20' subT"]]);
    expect(row.days[0].isKeyWorkout).toBe(true);
    expect(row.days[0].minutesText).toBe('50 min');
    expect(row.splitText).toContain('% easy');
  });

  it('marks a session that mentions a brick run', () => {
    const week = planWeek(1, {
      days: [
        planDay({ date: '2027-02-08', session: "Bike 3h + Brick 15' (10' HM pace, then easy)" }),
        planDay({ date: '2027-02-09', session: "Bike 3h with 2x40' @ 180-190W" }),
      ],
    });
    expect(weekRows([week])[0].days.map((day) => day.isBrick)).toEqual([true, false]);
  });

  it('splits two-a-days into AM and PM, the word bike out of the text, and shortens easy', () => {
    const week = planWeek(1, {
      days: [
        planDay({ date: '2027-01-06', session: "AM 8k easy | PM bike 60' with 3x12'" }),
        planDay({ date: '2027-01-07', session: 'AM 6k easy' }),
        planDay({ date: '2027-01-08', session: 'Bike 2h easy' }),
        planDay({ date: '2027-01-09', session: "90' easy" }),
        planDay({ date: '2027-01-10', session: '' }),
      ],
    });
    expect(weekRows([week])[0].days.map((day) => day.sessionParts)).toEqual([
      [['8k E'], ['', 'bike', " 60' with 3x12'"]],
      [['6k E'], ['']],
      [['', 'Bike', ' 2h E']],
      [["90' E"]],
      [],
    ]);
  });

  it('027 R10 - builder two-a-day texts split into halves', () => {
    const week = planWeek(1, {
      days: [
        planDay({ date: '2027-04-09', session: "AM 50' easy | PM Gym 40'" }),
        planDay({ date: '2027-04-10', session: "AM | PM Bike 60'" }),
      ],
    });
    expect(weekRows([week])[0].days.map((day) => day.sessionParts)).toEqual([
      [["50' E"], ["Gym 40'"]],
      [[''], ['', 'Bike', " 60'"]],
    ]);
  });
});

describe('isTrainingPlanResponse', () => {
  it('010 R10 - plan shape check accepts body without notes', () => {
    const plan = trainingPlan();
    expect('notes' in plan).toBe(false);
    expect(isTrainingPlanResponse(plan)).toBe(true);
    expect(isTrainingPlanResponse({ ...plan, weeks: 'x' })).toBe(false);
  });
});
