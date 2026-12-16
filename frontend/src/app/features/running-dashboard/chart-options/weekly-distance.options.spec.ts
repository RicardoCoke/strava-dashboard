import type { BarSeriesOption } from 'echarts';
import { WeekZoneSplit } from '../../../core/api/running-dashboard.models';
import { palette } from '../../../shared/chart/palette';
import { week } from '../../../testing/dashboard-fixtures';
import { buildWeeklyDistanceOptions, weekTooltipLines } from './weekly-distance.options';

// Feature 030. Invented weeks; the fixture week is 32.4 km split 25.9 / 4.9 / 1.6 / 0 (80 / 15 / 5 / 0 %).

interface Item {
  value: number | null;
  itemStyle?: { borderRadius: number[] | number };
}
type Formatter = (params: unknown) => string;

function split(km: [number, number, number, number], percent = [0, 0, 0, 0]): WeekZoneSplit {
  const [easyKm, subtKm, hardKm, noHrKm] = km;
  const [easyPercent, subtPercent, hardPercent, noHrPercent] = percent;
  return { easyKm, subtKm, hardKm, noHrKm, easyPercent, subtPercent, hardPercent, noHrPercent };
}

const current = week({
  weekStart: '2026-10-26',
  weekEnd: '2026-11-01',
  label: '26 Oct',
  distanceKm: 14,
  isCurrentWeek: true,
  zoneSplit: split([8, 2, 0, 4], [57, 14, 0, 29]),
});
const weeks = [week(), current];

function seriesOf(options = buildWeeklyDistanceOptions(weeks)): BarSeriesOption[] {
  return options.series as BarSeriesOption[];
}

function values(series: BarSeriesOption): (number | null)[] {
  return (series.data as Item[]).map((item) =>
    typeof item === 'object' && item ? item.value : item,
  );
}

describe('weekly distance zone bars (030)', () => {
  it('R7 - four stacked zone series in zone colours', () => {
    const zones = seriesOf().slice(0, 4);
    expect(zones.map((s) => s.name)).toEqual(['no HR', 'easy', 'subT', 'hard']);
    expect(new Set(zones.map((s) => s.stack)).size).toBe(1);
    expect(zones[0].stack).toBeTruthy();
    expect(zones.map((s) => (s.itemStyle as { color: string }).color)).toEqual([
      palette.secondary,
      palette.accent,
      palette.caution,
      palette.worse,
    ]);
    expect(zones.map(values)).toEqual([
      [0, 4],
      [25.9, 8],
      [4.9, 2],
      [1.6, 0],
    ]);
  });

  it("R7 - segments add up to the week's km", () => {
    const zones = seriesOf().slice(0, 4).map(values);
    weeks.forEach((w, i) => {
      const total = zones.reduce((sum, v) => sum + (v[i] ?? 0), 0);
      expect(total).toBeCloseTo(w.distanceKm, 5);
    });
  });

  it('R7 - only the top visible segment is rounded', () => {
    const cases = [
      week(),
      current,
      week({ distanceKm: 5, zoneSplit: split([0, 0, 0, 5]) }),
      week({ distanceKm: 0, runCount: 0, zoneSplit: split([0, 0, 0, 0]) }),
    ];
    const zones = seriesOf(buildWeeklyDistanceOptions(cases)).slice(0, 4);
    const rounded = cases.map((_, i) =>
      zones.filter((s) => (s.data as Item[])[i].itemStyle?.borderRadius !== 0).map((s) => s.name),
    );
    expect(rounded).toEqual([['hard'], ['subT'], ['no HR'], []]);
    expect((zones[3].data as Item[])[0].itemStyle?.borderRadius).toEqual([4, 4, 0, 0]);
  });

  it('R8 - current week has a thin outline and no accent colour', () => {
    const outline = seriesOf()[4];
    expect(outline).toMatchObject({ name: 'This week', silent: true, barGap: '-100%' });
    expect(outline.stack).toBeUndefined();
    expect(outline.data).toEqual([null, 14]);
    expect(outline.itemStyle).toEqual({
      color: 'transparent',
      borderColor: palette.text,
      borderWidth: 1,
      borderRadius: [4, 4, 0, 0],
    });
    const itemColors = seriesOf()
      .slice(0, 4)
      .flatMap((s) =>
        (s.data as Item[]).map((item) => (item.itemStyle as { color?: string }).color),
      );
    expect(itemColors.every((color) => color === undefined)).toBe(true);
  });

  it('R9 - tooltip shows km, runs and percent per zone', () => {
    expect(weekTooltipLines(week())).toEqual([
      '31 Aug – 6 Sep: 32.4 km · 4 runs',
      'easy 80% · subT 15% · hard 5%',
    ]);
    expect(weekTooltipLines(week({ isCurrentWeek: true }))[0]).toBe(
      '31 Aug – 6 Sep: 32.4 km · 4 runs (this week)',
    );
  });

  it('R9 - zero zones and missing splits leave lines out', () => {
    expect(weekTooltipLines(current)[1]).toBe('easy 57% · subT 14% · no HR 29%');
    expect(weekTooltipLines(week({ zoneSplit: split([0, 0, 0, 32.4], [0, 0, 0, 100]) }))[1]).toBe(
      'no HR 100%',
    );
    expect(weekTooltipLines(week({ zoneSplit: null }))).toHaveLength(1);
    expect(
      weekTooltipLines(week({ distanceKm: 0, runCount: 0, zoneSplit: split([0, 0, 0, 0]) })),
    ).toEqual(['31 Aug – 6 Sep: 0.0 km · 0 runs']);
  });

  it("R9 - formatter joins the week's lines for any segment", () => {
    const formatter = (buildWeeklyDistanceOptions(weeks).tooltip as { formatter: Formatter })
      .formatter;
    expect(formatter({ dataIndex: 1, seriesName: 'easy' })).toBe(
      '26 Oct – 1 Nov: 14.0 km · 4 runs (this week)<br/>easy 57% · subT 14% · no HR 29%',
    );
  });

  it('R10 - legend under the chart names the four zones and cannot hide them', () => {
    expect(buildWeeklyDistanceOptions(weeks).legend).toEqual({
      bottom: 0,
      data: ['no HR', 'easy', 'subT', 'hard'],
      selectedMode: false,
      textStyle: { color: palette.textMuted },
    });
  });

  it('R6 - without zones the bars are plain grey with no legend', () => {
    const plain = weeks.map((w) => ({ ...w, zoneSplit: null }));
    const options = buildWeeklyDistanceOptions(plain);
    const zones = seriesOf(options).slice(0, 4);
    expect(zones.map(values)).toEqual([
      [32.4, 14],
      [0, 0],
      [0, 0],
      [0, 0],
    ]);
    expect(options.legend).toBeUndefined();
    expect(seriesOf(options)[4].data).toEqual([null, 14]);
  });
});
