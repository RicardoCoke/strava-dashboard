import type { EChartsOption } from 'echarts';
import { CompareChart, ComparePoint, LapBlock } from '../../core/api/workout-compare.models';
import { ZoomWindow } from '../../shared/chart/chart';
import { baseChartStyle, valueAxisStyle } from '../../shared/chart/chart-theme';
import { palette } from '../../shared/chart/palette';
import { TOUCH_ZOOM } from '../../shared/chart/touch-zoom';
import { formatRaceTime } from '../../shared/format/duration';
import { formatPace } from '../../shared/format/pace';

// The stacked graphs of the Compare page (feature 035): one chart with a plot area per metric on one x axis.

export type CompareAxis = 'distance' | 'time';

/** 2x and 4x show half or a quarter of the x axis; a scroll bar under the graphs moves along to the rest. */
export type CompareZoom = 1 | 2 | 4;

/** Which of [earlier, later] is switched on. */
export type ShownRuns = [boolean, boolean];

export type MetricKey = 'pace' | 'power' | 'heartRate' | 'cadence';

export interface Metric {
  key: MetricKey;
  name: string;
  unit: string;
  value: (point: ComparePoint) => number | null;
  text: (value: number) => string;
}

/** Top to bottom. */
export const METRICS: Metric[] = [
  { key: 'pace', name: 'Pace', unit: '/km', value: (p) => p.paceSecondsPerKm, text: formatPace },
  { key: 'power', name: 'Power', unit: 'W', value: (p) => p.powerWatts, text: String },
  { key: 'heartRate', name: 'Heart rate', unit: 'bpm', value: (p) => p.heartRateBpm, text: String },
  { key: 'cadence', name: 'Cadence', unit: 'spm', value: (p) => p.cadenceSpm, text: String },
];

const SECONDS_PER_MINUTE = 60;
const COLOURS = [palette.secondary, palette.accent] as const;
const RUNS = [0, 1] as const;
const FILL_OPACITY = 0.12;
const BOUNDARY_OPACITY = 0.25;

/** The plot area's side margins in px; the lap strips use them too. */
export const PLOT_LEFT = 48;
export const PLOT_RIGHT = 12;
/** The open graphs share this height, so collapsing one makes the others taller. */
const GRAPHS_HEIGHT = 360;
export const LABEL_HEIGHT = 44;
const X_AXIS_HEIGHT = 44;
const SCROLL_BAR_HEIGHT = 40;

export interface GraphRow {
  metric: Metric;
  open: boolean;
  /** Top of the label row, which a collapsed graph keeps. */
  labelTop: number;
  top: number;
  height: number;
}

export interface GraphLayout {
  rows: GraphRow[];
  height: number;
}

/** The pixel positions shared by the chart and the label rows on top of it. */
export function graphLayout(
  metrics: Metric[],
  collapsed: MetricKey[],
  zoom: CompareZoom,
): GraphLayout {
  const open = metrics.filter((metric) => !collapsed.includes(metric.key));
  let y = 0;
  const rows = metrics.map((metric) => {
    const isOpen = open.includes(metric);
    const height = isOpen ? GRAPHS_HEIGHT / open.length : 0;
    const row = { metric, open: isOpen, labelTop: y, top: y + LABEL_HEIGHT, height };
    y = row.top + height + (metric === open.at(-1) ? X_AXIS_HEIGHT : 0);
    return row;
  });
  return { rows, height: y + (open.length > 0 && zoom > 1 ? SCROLL_BAR_HEIGHT : 0) };
}

const listFormat = new Intl.ListFormat('en-GB', { type: 'conjunction' });

/** "Pace, heart rate and cadence of two runs by distance". */
export function compareChartLabel(metrics: Metric[], axis: CompareAxis, intervals: boolean) {
  const names = listFormat.format(metrics.map((metric) => metric.name.toLowerCase()));
  const label = `${names[0].toUpperCase()}${names.slice(1)} of two runs by ${axis}`;
  return intervals ? `${label}, intervals only` : label;
}

function xOf(point: ComparePoint, axis: CompareAxis): number {
  return axis === 'distance' ? point.distanceKm : point.timeSeconds / SECONDS_PER_MINUTE;
}

/** The lap's [start, end] on the x axis. */
export function lapSpan(lap: LapBlock, axis: CompareAxis): [number, number] {
  return axis === 'distance'
    ? [lap.startKm, lap.endKm]
    : [lap.startSeconds / SECONDS_PER_MINUTE, lap.endSeconds / SECONDS_PER_MINUTE];
}

/**
 * Intervals: both runs' laps go rep, recovery, rep… slot by slot, so lap j of one run pairs with lap j of the other.
 * A pair spans from the later start to the later end, so its two cards line up; a lap without a partner follows on.
 */
export function pairedSpans(
  own: [number, number][],
  other: [number, number][],
): [number, number][] {
  let end = 0;
  return own.map(([ownStart, ownEnd], j) => {
    const [otherStart, otherEnd] = other[j] ?? [ownStart, ownEnd];
    const start = Math.max(ownStart, otherStart, end);
    end = Math.max(ownEnd, otherEnd, start);
    return [start, end];
  });
}

/** The end of the longer run, switched on or not, so a switch never moves the other run. */
export function xMax(charts: CompareChart[], axis: CompareAxis): number {
  return Math.max(
    ...charts.flatMap(({ points, laps }) => [
      ...points.slice(-1).map((point) => xOf(point, axis)),
      ...laps.slice(-1).map((lap) => lapSpan(lap, axis)[1]),
    ]),
  );
}

/** "2.40 km" or "12:30". */
export function xText(x: number, axis: CompareAxis): string {
  return axis === 'distance'
    ? `${x.toFixed(2)} km`
    : formatRaceTime(Math.round(x * SECONDS_PER_MINUTE));
}

/** The run's value at the cursor: that of the 10 seconds (or kilometre) the cursor is in. */
export function valueAt(
  points: ComparePoint[],
  metric: Metric,
  axis: CompareAxis,
  x: number | null,
): number | null {
  const point = x === null ? undefined : points.find((p) => xOf(p, axis) >= x);
  return point ? metric.value(point) : null;
}

/** The smallest and largest value drawn; null when there is none. */
function valueRange(points: ComparePoint[], metric: Metric): [number, number] | null {
  const values = points.map(metric.value).filter((value) => value !== null);
  if (values.length === 0) {
    return null;
  }
  const [min, max] = [Math.min(...values), Math.max(...values)];
  return min === max ? [min - 1, max + 1] : [min, max];
}

function zoomOption(zoom: CompareZoom, window: ZoomWindow, xAxisIndex: number[]) {
  // zoomLock keeps the window at the chosen width, so dragging only scrolls; the axes stay in place.
  const scrollBar = {
    type: 'slider' as const,
    filterMode: 'none' as const,
    zoomLock: true,
    brushSelect: false,
    showDetail: false,
    showDataShadow: false,
    height: 28,
    bottom: 6,
    left: PLOT_LEFT,
    right: PLOT_RIGHT,
    borderColor: palette.border,
    fillerColor: palette.zoomWindow,
    handleStyle: { color: palette.textMuted, borderColor: palette.border },
    moveHandleStyle: { color: palette.textMuted },
  };
  return { ...(zoom === 1 ? TOUCH_ZOOM : scrollBar), ...window, xAxisIndex };
}

export interface GraphsInput {
  charts: [CompareChart, CompareChart];
  shown: ShownRuns;
  layout: GraphLayout;
  axis: CompareAxis;
  zoom: CompareZoom;
  window: ZoomWindow;
  /** Per-km points are far apart, so each gets a dot. */
  symbols: boolean;
}

export function buildCompareOptions(input: GraphsInput): EChartsOption {
  const { charts, shown, axis } = input;
  const open = input.layout.rows.filter((row) => row.open);
  const runs = RUNS.filter((run) => shown[run]);
  const max = xMax(charts, axis);

  const xAxis = (gridIndex: number) => {
    const lowest = gridIndex === open.length - 1;
    return {
      ...valueAxisStyle(),
      type: 'value' as const,
      gridIndex,
      min: 0,
      max,
      splitLine: { show: false },
      axisLabel: { show: lowest, color: palette.textMuted, showMaxLabel: false },
      name: lowest ? (axis === 'distance' ? 'Distance (km)' : 'Time (min)') : '',
      nameLocation: 'middle' as const,
      nameGap: 26,
      axisPointer: {
        show: true,
        snap: false,
        lineStyle: { color: palette.textMuted, type: 'solid' as const },
        label: {
          show: lowest,
          formatter: ({ value }: { value: unknown }) => xText(Number(value), axis),
        },
      },
    };
  };

  const yAxis = (metric: Metric, gridIndex: number) => {
    const drawn = runs.flatMap((run) => charts[run].points);
    const range = valueRange(drawn, metric);
    const [low, high] = range ?? [0, 1];
    return {
      ...valueAxisStyle(),
      type: 'value' as const,
      gridIndex,
      // Faster is higher.
      inverse: metric.key === 'pace',
      min: low,
      max: high,
      interval: high - low,
      axisLabel: { show: range !== null, color: palette.textMuted, formatter: metric.text },
      axisPointer: { show: false },
    };
  };

  const line = (metric: Metric, gridIndex: number, run: 0 | 1) => ({
    type: 'line' as const,
    xAxisIndex: gridIndex,
    yAxisIndex: gridIndex,
    showSymbol: input.symbols,
    connectNulls: false,
    lineStyle: { color: COLOURS[run], width: 1.5 },
    itemStyle: { color: COLOURS[run] },
    // Down to the bottom of the graph, which is the largest value on the inverted pace axis.
    areaStyle: {
      color: COLOURS[run],
      opacity: FILL_OPACITY,
      origin: metric.key === 'pace' ? ('end' as const) : ('start' as const),
    },
    data: charts[run].points.map((point) => [xOf(point, axis), metric.value(point)]),
    markLine: {
      silent: true,
      symbol: 'none',
      label: { show: false },
      lineStyle: { color: COLOURS[run], opacity: BOUNDARY_OPACITY, type: 'solid' as const },
      data: [...new Set(charts[run].laps.flatMap((lap) => lapSpan(lap, axis)))].map((x) => ({
        xAxis: x,
      })),
    },
  });

  return {
    ...baseChartStyle(),
    animation: false,
    // Without 'none' ECharts may shrink a plot area to fit its labels, and the graphs and strips no longer line up.
    grid: open.map(({ top, height }) => ({
      left: PLOT_LEFT,
      right: PLOT_RIGHT,
      top,
      height,
      outerBoundsMode: 'none' as const,
    })),
    tooltip: { trigger: 'axis', showContent: false },
    axisPointer: { link: [{ xAxisIndex: 'all' }] },
    xAxis: open.map((_, i) => xAxis(i)),
    yAxis: open.map(({ metric }, i) => yAxis(metric, i)),
    series: open.flatMap(({ metric }, i) => runs.map((run) => line(metric, i, run))),
    dataZoom: [
      zoomOption(
        input.zoom,
        input.window,
        open.map((_, i) => i),
      ),
    ],
  };
}
