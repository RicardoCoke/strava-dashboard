import type { BarSeriesOption } from 'echarts';
import { WeekZoneSplit } from '../../../core/api/running-dashboard.models';
import { palette } from '../../../shared/chart/palette';
import { week } from '../../../testing/dashboard-fixtures';
import { buildWeeklyDistanceOptions, weekTooltipLines } from './weekly-distance.options';

// Features 030 and 035. Invented weeks; the fixture week is 32.4 km: 25.9 in Z1, 4.9 in Z3, 1.6 in Z6 (80 / 15 / 5 %).

interface Item {
  value: number | null;
  itemStyle?: { borderRadius: number[] | number };
}
type Formatter = (params: unknown) => string;

/** Z1, Z3, Z6 and no HR; the other zones are 0. */
function split(km: [number, number, number, number], percent = [0, 0, 0, 0]): WeekZoneSplit {
  const zones = ([z1, z3, z6]: number[]) => [z1, 0, z3, 0, 0, z6, 0];
  return {
    zoneKm: zones(km),
    noHrKm: km[3],
    zonePercents: zones(percent),
    noHrPercent: percent[3],
  };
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
const NAMES = ['no HR', 'Z1', 'Z2', 'Z3', 'Z4', 'Z5', 'Z6', 'Z7'];

function seriesOf(options = buildWeeklyDistanceOptions(weeks)): BarSeriesOption[] {
  return options.series as BarSeriesOption[];
}

function values(series: BarSeriesOption): (number | null)[] {
  return (series.data as Item[]).map((item) =>
    typeof item === 'object' && item ? item.value : item,
  );
}

describe('weekly distance zone bars (030)', () => {
  it('035 R15 - no HR, then seven stacked zone series in zone colours', () => {
    const zones = seriesOf().slice(0, 8);
    expect(zones.map((s) => s.name)).toEqual(NAMES);
    expect(new Set(zones.map((s) => s.stack)).size).toBe(1);
    expect(zones[0].stack).toBeTruthy();
    expect(zones.map((s) => (s.itemStyle as { color: string }).color)).toEqual([
      palette.secondary,
      ...palette.hrZones,
    ]);
    expect(zones.map(values)).toEqual([
      [0, 4],
      [25.9, 8],
      [0, 0],
      [4.9, 2],
      [0, 0],
      [0, 0],
      [1.6, 0],
      [0, 0],
    ]);
  });

  it("R7 - segments add up to the week's km", () => {
    const zones = seriesOf().slice(0, 8).map(values);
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
    const zones = seriesOf(buildWeeklyDistanceOptions(cases)).slice(0, 8);
    const rounded = cases.map((_, i) =>
      zones.filter((s) => (s.data as Item[])[i].itemStyle?.borderRadius !== 0).map((s) => s.name),
    );
    expect(rounded).toEqual([['Z6'], ['Z3'], ['no HR'], []]);
    expect((zones[6].data as Item[])[0].itemStyle?.borderRadius).toEqual([4, 4, 0, 0]);
  });

  it('R8 - current week has a thin outline and no accent colour', () => {
    const outline = seriesOf()[8];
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
      .slice(0, 8)
      .flatMap((s) =>
        (s.data as Item[]).map((item) => (item.itemStyle as { color?: string }).color),
      );
    expect(itemColors.every((color) => color === undefined)).toBe(true);
  });

  it('R9 - tooltip shows km, runs and percent per zone', () => {
    expect(weekTooltipLines(week())).toEqual([
      '31 Aug – 6 Sep: 32.4 km · 4 runs',
      'Z1 80% · Z3 15% · Z6 5%',
    ]);
    expect(weekTooltipLines(week({ isCurrentWeek: true }))[0]).toBe(
      '31 Aug – 6 Sep: 32.4 km · 4 runs (this week)',
    );
  });

  it('R9 - zero zones and missing splits leave lines out', () => {
    expect(weekTooltipLines(current)[1]).toBe('Z1 57% · Z3 14% · no HR 29%');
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
    expect(formatter({ dataIndex: 1, seriesName: 'Z1' })).toBe(
      '26 Oct – 1 Nov: 14.0 km · 4 runs (this week)<br/>Z1 57% · Z3 14% · no HR 29%',
    );
  });

  it('035 R15 - legend under the chart names the zones and cannot hide them', () => {
    expect(buildWeeklyDistanceOptions(weeks).legend).toEqual({
      bottom: 0,
      data: NAMES,
      selectedMode: false,
      textStyle: { color: palette.textMuted },
    });
  });

  it('R6 - without zones the bars are plain grey with no legend', () => {
    const plain = weeks.map((w) => ({ ...w, zoneSplit: null }));
    const options = buildWeeklyDistanceOptions(plain);
    const zones = seriesOf(options).slice(0, 8);
    expect(zones.map(values)).toEqual([[32.4, 14], ...Array(7).fill([0, 0])]);
    expect(options.legend).toBeUndefined();
    expect(seriesOf(options)[8].data).toEqual([null, 14]);
  });
});
