import { weightDay, weightWeek } from '../../testing/weight-fixtures';
import { emptyText, isEmpty, weekRows } from './weight.view';

describe('weight view', () => {
  it('R10 - week rows text, sign and tone', () => {
    const rows = weekRows([
      weightWeek(),
      weightWeek({
        weekStart: '2026-11-30',
        weekEnd: '2026-12-06',
        changeKg: 0.3,
        inProgress: false,
      }),
      weightWeek({
        weekStart: '2026-11-23',
        weekEnd: '2026-11-29',
        changeKg: 0,
        inProgress: false,
      }),
    ]);
    expect(rows.map((row) => [row.label, row.average, row.change, row.tone])).toEqual([
      ['7 Dec – 13 Dec', '82.4 kg', '-0.5', 'better'],
      ['30 Nov – 6 Dec', '82.4 kg', '+0.3', 'worse'],
      ['23 Nov – 29 Nov', '82.4 kg', '0.0', 'neutral'],
    ]);
    expect(rows.map((row) => row.key)).toEqual(['2026-12-07', '2026-11-30', '2026-11-23']);
  });

  it('R10 - no weigh-ins and in progress rows', () => {
    const [empty, first] = weekRows([
      weightWeek({ averageKg: null, changeKg: null }),
      weightWeek({ weekStart: '2026-11-30', changeKg: null, inProgress: false }),
    ]);
    expect(empty).toEqual(
      expect.objectContaining({
        average: 'no weigh-ins',
        change: null,
        tone: null,
        inProgress: true,
      }),
    );
    expect(first).toEqual(
      expect.objectContaining({ average: '82.4 kg', change: null, tone: null, inProgress: false }),
    );
  });

  it('R11 - empty text and emptiness', () => {
    expect(emptyText(30)).toBe('No weigh-ins in the last 30 days.');
    expect(isEmpty([weightDay({ weightKg: null }), weightDay({ weightKg: null })])).toBe(true);
    expect(isEmpty([weightDay({ weightKg: null }), weightDay()])).toBe(false);
  });
});
