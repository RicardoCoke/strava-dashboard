import type { EChartsOption } from 'echarts';
import { WeightDay, WeightRange } from '../../core/api/weight.models';
import {
  baseChartStyle,
  categoryAxisStyle,
  tooltipStyle,
  valueAxisStyle,
} from '../../shared/chart/chart-theme';
import { palette } from '../../shared/chart/palette';
import { formatDayMonth, formatShortDate } from '../../shared/format/dates';
import { formatOneDecimal } from '../../shared/format/numbers';

export function weightChartLabel(range: WeightRange): string {
  return `Weight per day with trend and 2-week projection, last ${range} days`;
}

/** The date, then the weigh-in, trend and projection when present. Numbers, dates and fixed words only. */
export function weightTooltipLines(day: WeightDay): string[] {
  const lines = [formatShortDate(day.date)];
  if (day.weightKg !== null) {
    lines.push(`Weigh-in ${formatOneDecimal(day.weightKg)} kg`);
  }
  if (day.trendKg !== null) {
    lines.push(`Trend ${formatOneDecimal(day.trendKg)} kg`);
  }
  if (day.bandLowerKg !== null && day.bandUpperKg !== null) {
    lines.push(
      `Projection ${formatOneDecimal(day.bandLowerKg)}–${formatOneDecimal(day.bandUpperKg)} kg`,
    );
  }
  return lines;
}

/** Dots, a trend line and the projection band: a hidden lower edge with the band stacked on it. Nulls stay gaps. */
export function buildWeightOptions(days: WeightDay[]): EChartsOption {
  const band = {
    type: 'line' as const,
    stack: 'projection',
    showSymbol: false,
    lineStyle: { width: 0 },
  };
  return {
    ...baseChartStyle(),
    grid: { left: 48, right: 16, top: 40, bottom: 32 },
    tooltip: {
      ...tooltipStyle(),
      trigger: 'axis',
      formatter: (params) => {
        const first = (Array.isArray(params) ? params[0] : params) as { dataIndex: number };
        return weightTooltipLines(days[first.dataIndex]).join('<br/>');
      },
    },
    xAxis: {
      ...categoryAxisStyle(),
      type: 'category',
      data: days.map((day) => formatDayMonth(day.date)),
    },
    // scale: weights sit far from 0, so the axis fits the data instead of starting at 0.
    yAxis: { ...valueAxisStyle(), type: 'value', name: 'Weight (kg)', scale: true },
    series: [
      {
        type: 'scatter',
        name: 'Weigh-ins',
        itemStyle: { color: palette.weighIn },
        data: days.map((day) => day.weightKg),
      },
      {
        type: 'line',
        name: 'Trend',
        showSymbol: false,
        connectNulls: false,
        lineStyle: { width: 2, color: palette.weightTrend },
        itemStyle: { color: palette.weightTrend },
        data: days.map((day) => day.trendKg),
      },
      { ...band, name: 'Projection low', silent: true, data: days.map((day) => day.bandLowerKg) },
      {
        ...band,
        name: 'Projection',
        areaStyle: { color: palette.weightBand },
        itemStyle: { color: palette.weightBand },
        data: days.map((day) =>
          day.bandLowerKg === null || day.bandUpperKg === null
            ? null
            : day.bandUpperKg - day.bandLowerKg,
        ),
      },
    ],
  };
}
