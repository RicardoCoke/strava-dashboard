import { chartLabel, inSpan, noDataText, rangeSpan, timeAxisSpan } from './graph-range';

describe('graph range (028)', () => {
  it('R3 - last N days end today, also across DST', () => {
    expect(rangeSpan(30, '2026-12-09')).toEqual({
      start: '2026-11-10',
      end: '2026-12-09',
      days: 30,
    });
    expect(rangeSpan(60, '2026-12-09')?.start).toBe('2026-10-11');
    expect(rangeSpan(90, '2026-12-09')?.start).toBe('2026-09-11');
    expect(rangeSpan(30, '2026-11-05')?.start).toBe('2026-10-07');
  });

  it('R2 - Default, or no response yet, has no span', () => {
    expect(rangeSpan('default', '2026-12-09')).toBeNull();
    expect(rangeSpan(30, undefined)).toBeNull();
  });

  it('R3 - keeps items on or after the start, all of them on Default', () => {
    const span = rangeSpan(30, '2026-12-09');
    const items = [{ date: '2026-11-09' }, { date: '2026-11-10' }, { date: '2026-12-09' }];
    expect(inSpan(items, span, (item) => item.date).map((item) => item.date)).toEqual([
      '2026-11-10',
      '2026-12-09',
    ]);
    expect(inSpan(items, null, (item) => item.date)).toBe(items);
  });

  it('R3 - time axis spans the period, untouched on Default', () => {
    expect(timeAxisSpan(rangeSpan(30, '2026-12-09'))).toEqual({
      min: '2026-11-10',
      max: '2026-12-09',
    });
    expect(timeAxisSpan(null)).toEqual({});
  });

  it('R7 / R9 - texts name the picked period', () => {
    const span = rangeSpan(60, '2026-12-09');
    expect(noDataText(span!)).toBe('No data in the last 60 days');
    expect(chartLabel('VO2max per week, last 6 months', span)).toBe(
      'VO2max per week, last 60 days',
    );
    expect(chartLabel('VO2max per week, last 6 months', null)).toBe(
      'VO2max per week, last 6 months',
    );
    expect(chartLabel('Efficiency factor per run', span)).toBe('Efficiency factor per run');
  });
});
