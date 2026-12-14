import { weightDay } from '../../testing/weight-fixtures';
import { buildWeightOptions, weightChartLabel, weightTooltipLines } from './weight.options';

interface Series {
  type: string;
  name: string;
  stack?: string;
  silent?: boolean;
  areaStyle?: object;
  data: (number | null)[];
}

describe('weight options', () => {
  const days = [
    weightDay({ date: '2026-12-08', bandLowerKg: null, bandUpperKg: null }),
    weightDay(),
    weightDay({ date: '2026-12-10', weightKg: null, trendKg: null }),
  ];
  const options = buildWeightOptions(days);
  const series = options.series as Series[];

  it('R9 - axes and four series with nulls kept', () => {
    expect((options.xAxis as { data: string[] }).data).toEqual(['8 Dec', '9 Dec', '10 Dec']);
    expect(options.yAxis).toEqual(expect.objectContaining({ name: 'Weight (kg)', scale: true }));
    expect(series.map((s) => [s.type, s.name])).toEqual([
      ['scatter', 'Weigh-ins'],
      ['line', 'Trend'],
      ['line', 'Projection low'],
      ['line', 'Projection'],
    ]);
    expect(series[0].data).toEqual([82.1, 82.1, null]);
    expect(series[1].data).toEqual([82.32, 82.32, null]);
  });

  it('R9 - band stacked from lower edge', () => {
    const [, , low, band] = series;
    expect(low.stack).toBe('projection');
    expect(band.stack).toBe('projection');
    expect(low.silent).toBe(true);
    expect(low.areaStyle).toBeUndefined();
    expect(band.areaStyle).toEqual({ color: 'rgba(0, 241, 159, 0.12)' });
    expect(low.data).toEqual([null, 81.62, 81.62]);
    expect(band.data[0]).toBeNull();
    expect(band.data[1]).toBeCloseTo(1.26, 5);
  });

  it('R9 - tooltip lines for a day', () => {
    expect(weightTooltipLines(weightDay())).toEqual([
      'Wed 9 Dec',
      'Weigh-in 82.1 kg',
      'Trend 82.3 kg',
      'Projection 81.6–82.9 kg',
    ]);
    expect(
      weightTooltipLines(
        weightDay({ weightKg: null, trendKg: null, bandLowerKg: null, bandUpperKg: null }),
      ),
    ).toEqual(['Wed 9 Dec']);
  });

  it('R9 - aria label names the range', () => {
    expect(weightChartLabel(90)).toBe(
      'Weight per day with trend and 2-week projection, last 90 days',
    );
    expect(weightChartLabel(7)).toBe(
      'Weight per day with trend and 2-week projection, last 7 days',
    );
  });

  it('R9 - no legend', () => {
    expect(options.legend).toBeUndefined();
  });
});
