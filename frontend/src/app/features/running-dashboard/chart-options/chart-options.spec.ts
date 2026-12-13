import type { LineSeriesOption } from 'echarts';
import { hrType, week } from '../../../testing/dashboard-fixtures';
import {
  buildHeartRateTrendOptions,
  hrPointTooltip,
  hrTrendText,
} from './heart-rate-trend.options';
import { buildWeeklyDistanceOptions } from './weekly-distance.options';

describe('chart option builders', () => {
  // Colours, tooltip and current week moved to weekly-distance.options.spec.ts (030).
  it('R8 - weekly options have km axis and labels', () => {
    const options = buildWeeklyDistanceOptions([week(), week({ label: '26 Oct' })]);

    expect(options.xAxis).toMatchObject({ type: 'category', data: ['31 Aug', '26 Oct'] });
    expect(options.yAxis).toMatchObject({ name: 'km' });
  });

  it('R9 - selecting a type shows its points and trend', () => {
    const options = buildHeartRateTrendOptions(hrType());

    expect(options.xAxis).toMatchObject({ type: 'time' });
    expect(options.yAxis).toMatchObject({ name: 'Avg HR (bpm)', scale: true });
    const [points, trend] = options.series as LineSeriesOption[];
    expect((points.data as { value: [string, number] }[]).map((d) => d.value)).toEqual([
      ['2026-06-01', 150],
      ['2026-07-01', 146],
      ['2026-08-01', 142],
    ]);
    expect(trend.lineStyle).toMatchObject({ type: 'dashed' });
    expect(trend.data).toEqual([
      ['2026-06-01', 150],
      ['2026-08-01', 142],
    ]);

    expect(
      hrPointTooltip({
        date: '2026-10-12',
        averageHeartRateBpm: 142.3,
        distanceKm: 8.2,
        treadmill: false,
        rising: false,
      }),
    ).toBe('12 Oct 2026 · 142.3 bpm · 8.2 km');
    expect(
      hrPointTooltip({
        date: '2026-10-12',
        averageHeartRateBpm: 142.3,
        distanceKm: 8.2,
        treadmill: true,
        rising: false,
      }),
    ).toBe('12 Oct 2026 · 142.3 bpm · 8.2 km · Treadmill');
    expect(
      hrTrendText({ startDate: '', startBpm: 150, endDate: '', endBpm: 142, changeBpm: -8 }),
    ).toBe('Trend: −8.0 bpm over the period (lower = fitter)');
  });

  it('R12 - HR options without a trend have no trend series', () => {
    const options = buildHeartRateTrendOptions(hrType({ hasEnoughData: false, trend: null }));
    expect((options.series as LineSeriesOption[]).map((s) => s.name)).not.toContain('Trend');
  });
});
