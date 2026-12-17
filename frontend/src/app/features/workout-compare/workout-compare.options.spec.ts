import { palette } from '../../shared/chart/palette';
import { comparison, withoutPower } from '../../testing/workout-compare-fixtures';
import {
  GraphsInput,
  METRICS,
  MetricKey,
  buildCompareOptions,
  compareChartLabel,
  graphLayout,
  pairedSpans,
  valueAt,
  xMax,
  xText,
} from './workout-compare.options';

interface Axis {
  gridIndex: number;
  min: number;
  max: number;
  interval: number;
  inverse: boolean;
  name: string;
  axisLabel: { show: boolean; formatter: (value: number) => string };
}
interface Series {
  xAxisIndex: number;
  yAxisIndex: number;
  showSymbol: boolean;
  connectNulls: boolean;
  lineStyle: { color: string };
  areaStyle: { origin: string; opacity: number };
  data: [number, number | null][];
  markLine: { data: { xAxis: number }[]; lineStyle: { color: string; opacity: number } };
}

const runs = comparison().runs;

function build(overrides: Partial<GraphsInput> = {}, collapsed: MetricKey[] = []) {
  const zoom = overrides.zoom ?? 1;
  const options = buildCompareOptions({
    charts: runs,
    shown: [true, true],
    layout: graphLayout(METRICS, collapsed, zoom),
    axis: 'distance',
    zoom,
    window: { start: 0, end: 100 / zoom },
    symbols: false,
    ...overrides,
  });
  return {
    grids: options.grid as { left: number; right: number; top: number; height: number }[],
    x: options.xAxis as unknown as Axis[],
    y: options.yAxis as unknown as Axis[],
    series: options.series as unknown as Series[],
    dataZoom: options.dataZoom as Record<string, unknown>[],
    options,
  };
}

describe('compare graphs options (035)', () => {
  it('R3 - one grid per metric on one x range', () => {
    const { grids, x, series } = build();

    expect(grids.length).toBe(4);
    expect(new Set(grids.map((grid) => `${grid.left} ${grid.right}`)).size).toBe(1);
    expect(x.map((axis) => [axis.gridIndex, axis.min, axis.max])).toEqual([
      [0, 0, 2],
      [1, 0, 2],
      [2, 0, 2],
      [3, 0, 2],
    ]);
    expect(x.map((axis) => [axis.axisLabel.show, axis.name])).toEqual([
      [false, ''],
      [false, ''],
      [false, ''],
      [true, 'Distance (km)'],
    ]);
    // Pace, power, heart rate, cadence; the earlier run, then the later one.
    expect(series.map((s) => [s.yAxisIndex, s.data[0][1]])).toEqual([
      [0, 360],
      [0, 300],
      [1, 200],
      [1, 240],
      [2, 139],
      [2, 150],
      [3, 170],
      [3, 172],
    ]);
  });

  it('R3 - lines in the run colours, filled down to the bottom', () => {
    const { series, y } = build();
    expect(series.slice(0, 2).map((s) => s.lineStyle.color)).toEqual([
      palette.secondary,
      palette.accent,
    ]);
    expect(series.every((s) => !s.connectNulls && s.areaStyle.opacity === 0.12)).toBe(true);
    // Faster is higher, so the bottom of the pace graph is its largest value.
    expect(y.map((axis) => axis.inverse)).toEqual([true, false, false, false]);
    expect(series.map((s) => s.areaStyle.origin)).toEqual([
      'end',
      'end',
      ...Array(6).fill('start'),
    ]);
    expect(series[0].showSymbol).toBe(false);
    expect(build({ symbols: true }).series[0].showSymbol).toBe(true);
  });

  it('R3 - y axis shows min and max', () => {
    const { y } = build();
    expect(y.map((axis) => [axis.min, axis.max, axis.interval])).toEqual([
      [238, 360, 122],
      [200, 286, 86],
      [139, 165, 26],
      [170, 179, 9],
    ]);
    expect(y[0].axisLabel.formatter(238)).toBe('3:58');
    expect(y[2].axisLabel.formatter(139)).toBe('139');

    // Only the runs switched on count, and equal values get room around them.
    expect(build({ shown: [false, true] }).y.map((axis) => [axis.min, axis.max])).toEqual([
      [299, 301],
      [240, 250],
      [150, 152],
      [172, 174],
    ]);
  });

  it('R12 - a metric the run on screen lacks has an empty graph', () => {
    const charts: GraphsInput['charts'] = [
      { ...runs[0], points: withoutPower(runs[0].points) },
      runs[1],
    ];
    const { y, series } = build({ charts, shown: [true, false] });
    expect(y[1].axisLabel.show).toBe(false);
    expect(series[1].data.every(([, value]) => value === null)).toBe(true);
  });

  it('R3 - time axis in minutes, and the x range covers both runs whatever is switched on', () => {
    const { x, series } = build({ axis: 'time', shown: [false, true] });
    expect(x[3]).toMatchObject({ max: 10, name: 'Time (min)' });
    expect(series[0].data.map(([minutes]) => minutes)).toEqual([2.5, 5]);
    expect(xMax([{ ...runs[0], laps: [] }, runs[1]], 'distance')).toBe(2);
  });

  it('R3 - chart label names the shown metrics', () => {
    expect(compareChartLabel(METRICS, 'distance', false)).toBe(
      'Pace, power, heart rate and cadence of two runs by distance',
    );
    expect(compareChartLabel([METRICS[0], METRICS[2]], 'time', true)).toBe(
      'Pace and heart rate of two runs by time, intervals only',
    );
  });

  it('R4 - linked cursor', () => {
    const { options } = build();
    expect(options.axisPointer).toEqual({ link: [{ xAxisIndex: 'all' }] });
    expect(options.tooltip).toEqual({ trigger: 'axis', showContent: false });
    expect([xText(2.4, 'distance'), xText(12.5, 'time')]).toEqual(['2.40 km', '12:30']);
  });

  it('R4 - the value of the first point at or after the cursor', () => {
    const [pace, , heartRate] = METRICS;
    const at = (x: number | null) => valueAt(runs[0].points, pace, 'distance', x);
    expect([at(0), at(0.5), at(1.01), at(2)]).toEqual([360, 360, 240, 238]);
    expect([at(null), at(2.01)]).toEqual([null, null]);
    expect(valueAt(runs[0].points, heartRate, 'time', 9)).toBeNull();

    // Between the end of the later run's rep (2:00) and the start of the next (3:20) there is a gap.
    const later = comparison().intervals?.[1].points ?? [];
    const gap = [2, 3, 3.5].map((minutes) => valueAt(later, pace, 'time', minutes));
    expect(gap).toEqual([236, null, 235]);
  });

  it('R5 - open graphs share the height', () => {
    const all = graphLayout(METRICS, [], 1);
    expect(all.rows.map((row) => row.height)).toEqual([90, 90, 90, 90]);
    expect(all.rows.map((row) => row.labelTop)).toEqual([0, 134, 268, 402]);

    // The x axis follows the lowest open graph; the collapsed label rows come after it.
    const two = graphLayout(METRICS, ['power', 'cadence'], 1);
    expect(two.rows.map((row) => row.height)).toEqual([180, 0, 180, 0]);
    expect(two.rows.map((row) => row.labelTop)).toEqual([0, 224, 268, 536]);
    expect(two.height).toBe(580);
    expect(graphLayout(METRICS, ['power', 'cadence'], 2).height).toBe(620);

    const none = graphLayout(METRICS, ['pace', 'power', 'heartRate', 'cadence'], 4);
    expect(none.height).toBe(4 * 44);

    const { grids, series } = build({}, ['power', 'cadence']);
    expect(grids.length).toBe(2);
    expect(series.length).toBe(4);
  });

  it('035 R7 - intervals pair the laps, so both strips end together', () => {
    // Slot 1: 3-min rep and rest against 6-min rep and rest; slot 2: rep 2 of both; the shorter run has a third rep.
    const threes: [number, number][] = [
      [0, 3],
      [3, 4],
      [7, 10],
      [10, 14],
      [14, 17],
    ];
    const sixes: [number, number][] = [
      [0, 6],
      [6, 7],
      [7, 13],
    ];
    expect(pairedSpans(threes, sixes)).toEqual([
      [0, 6],
      [6, 7],
      [7, 13],
      [13, 14],
      [14, 17],
    ]);
    expect(pairedSpans(sixes, threes)).toEqual([
      [0, 6],
      [6, 7],
      [7, 13],
    ]);
  });

  it('R7 - boundary lines per run', () => {
    const lines = (axis: 'distance' | 'time') =>
      build({ axis }).series.map((s) => s.markLine.data.map(({ xAxis }) => xAxis));
    expect(lines('distance').slice(0, 2)).toEqual([
      [0, 1, 2],
      [0, 1],
    ]);
    expect(lines('time').slice(0, 2)).toEqual([
      [0, 6, 10],
      [0, 5],
    ]);
    const { markLine } = build({ shown: [false, true] }).series[0];
    expect(markLine.lineStyle).toMatchObject({ color: palette.accent, opacity: 0.25 });
  });

  it('R18 - pinch at 1x, scroll bar at 2x and 4x, for all graphs from the given window', () => {
    expect(build().dataZoom).toEqual([
      expect.objectContaining({ type: 'inside', start: 0, end: 100, xAxisIndex: [0, 1, 2, 3] }),
    ]);
    const { dataZoom } = build({ zoom: 4, window: { start: 25, end: 50 } }, ['cadence']);
    expect(dataZoom).toEqual([
      expect.objectContaining({
        type: 'slider',
        zoomLock: true,
        start: 25,
        end: 50,
        xAxisIndex: [0, 1, 2],
      }),
    ]);
  });
});
