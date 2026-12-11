import type { EChartsOption } from 'echarts';
import { RecoveryZone, RingsHistoryDay, SickMark } from '../../core/api/rings.models';
import {
  baseChartStyle,
  categoryAxisStyle,
  tooltipStyle,
  valueAxisStyle,
} from '../../shared/chart/chart-theme';
import { palette } from '../../shared/chart/palette';
import { formatDayMonth, formatShortDate } from '../../shared/format/dates';
import { formatOneDecimal } from '../../shared/format/numbers';

export type HistoryMetric = 'sleep' | 'recovery' | 'strain';

const LINE_WIDTH = 2;
const PERCENT_MAX = 100;
const STRAIN_MAX = 21;

const ZONE_COLOURS: Record<RecoveryZone, string> = {
  green: palette.recoveryGreen,
  yellow: palette.recoveryYellow,
  red: palette.recoveryRed,
};

const LABELS: Record<HistoryMetric, string> = {
  sleep: 'Sleep performance',
  recovery: 'Recovery score',
  strain: 'Strain',
};

export function historyChartLabel(metric: HistoryMetric, range: number): string {
  return `${LABELS[metric]} per day, last ${range} days`;
}

export function isEmptySeries(values: (number | null)[]): boolean {
  return values.every((value) => value === null);
}

/** "Sleep 82%", "Recovery 75% (green)", "Strain 12.9" or "Sleep no data". Dates and numbers only. */
export function historyTooltipLine(metric: HistoryMetric, day: RingsHistoryDay): string {
  switch (metric) {
    case 'sleep':
      return day.sleepPercent === null ? 'Sleep no data' : `Sleep ${day.sleepPercent}%`;
    case 'recovery':
      return day.recoveryPercent === null
        ? 'Recovery no data'
        : `Recovery ${day.recoveryPercent}% (${day.recoveryZone})`;
    case 'strain':
      return day.strain === null ? 'Strain no data' : `Strain ${formatOneDecimal(day.strain)}`;
  }
}

const SICK_TEXT: Record<SickMark, string> = { possible: 'Sick?', confirmed: 'Sick' };

/** The date, the metric's line and, on a marked day, "Sick?" or "Sick" (026 R6). Fixed words only. */
export function historyTooltip(metric: HistoryMetric, day: RingsHistoryDay): string {
  const sick = day.sick === null ? '' : `<br/>${SICK_TEXT[day.sick]}`;
  return `${formatShortDate(day.date)}<br/>${historyTooltipLine(metric, day)}${sick}`;
}

/** A soft red band behind each marked day, the whole plot height (026 R5). */
function sickBands(days: RingsHistoryDay[]) {
  return {
    silent: true,
    itemStyle: { color: palette.sickBand },
    data: days
      .filter((day) => day.sick !== null)
      .map((day) => {
        const x = formatDayMonth(day.date);
        return [{ xAxis: x }, { xAxis: x }] as [{ xAxis: string }, { xAxis: string }];
      }),
  };
}

function frame(
  days: RingsHistoryDay[],
  metric: HistoryMetric,
  yAxis: { name: string; max: number },
): EChartsOption {
  return {
    ...baseChartStyle(),
    grid: { left: 48, right: 16, top: 40, bottom: 32 },
    tooltip: {
      ...tooltipStyle(),
      trigger: 'axis',
      formatter: (params) => {
        const first = (Array.isArray(params) ? params[0] : params) as { dataIndex: number };
        return historyTooltip(metric, days[first.dataIndex]);
      },
    },
    xAxis: {
      ...categoryAxisStyle(),
      // A hidden tick on every day: a one-day sick band snaps to ticks, so at 90 days it'd span several days.
      axisTick: { show: false, interval: 0 },
      type: 'category',
      data: days.map((day) => formatDayMonth(day.date)),
    },
    yAxis: { ...valueAxisStyle(), type: 'value', min: 0, ...yAxis },
  };
}

/** Nulls stay null and `connectNulls` is off, so a missing day is a gap; symbols keep a lone day visible. */
function line(name: string, color: string, values: (number | null)[]) {
  return {
    type: 'line' as const,
    name,
    showSymbol: true,
    connectNulls: false,
    lineStyle: { width: LINE_WIDTH, color },
    itemStyle: { color },
    data: values,
  };
}

/**
 * On a line series ECharts draws a one-day markArea with no width; on a bar series it spans the day's column.
 * So the line graphs get this empty bar series, which only carries the bands (026 R5).
 */
function sickBandSeries(days: RingsHistoryDay[]) {
  return { type: 'bar' as const, silent: true, data: [], markArea: sickBands(days) };
}

export function buildSleepHistoryOptions(days: RingsHistoryDay[]): EChartsOption {
  const name = 'Sleep (%)';
  return {
    ...frame(days, 'sleep', { name, max: PERCENT_MAX }),
    series: [
      line(
        name,
        palette.sleep,
        days.map((day) => day.sleepPercent),
      ),
      sickBandSeries(days),
    ],
  };
}

/** Bars coloured by the backend's zone, not recomputed here. */
export function buildRecoveryHistoryOptions(days: RingsHistoryDay[]): EChartsOption {
  const name = 'Recovery (%)';
  return {
    ...frame(days, 'recovery', { name, max: PERCENT_MAX }),
    series: [
      {
        type: 'bar',
        name,
        data: days.map((day) =>
          day.recoveryPercent === null || day.recoveryZone === null
            ? null
            : { value: day.recoveryPercent, itemStyle: { color: ZONE_COLOURS[day.recoveryZone] } },
        ),
        markArea: sickBands(days),
      },
    ],
  };
}

export function buildStrainHistoryOptions(days: RingsHistoryDay[]): EChartsOption {
  const name = 'Strain (0–21)';
  return {
    ...frame(days, 'strain', { name, max: STRAIN_MAX }),
    series: [
      line(
        name,
        palette.strain,
        days.map((day) => day.strain),
      ),
      sickBandSeries(days),
    ],
  };
}
