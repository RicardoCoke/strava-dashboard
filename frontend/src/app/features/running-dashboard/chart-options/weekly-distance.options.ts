import type { BarSeriesOption, EChartsOption } from 'echarts';
import { WeekTotal, WeekZoneSplit } from '../../../core/api/running-dashboard.models';
import {
  baseChartStyle,
  categoryAxisStyle,
  tooltipStyle,
  valueAxisStyle,
} from '../../../shared/chart/chart-theme';
import { palette } from '../../../shared/chart/palette';
import { formatDayMonth } from '../../../shared/format/dates';
import { formatRuns } from '../../../shared/format/numbers';

const BAR_MAX_WIDTH = 28;
const ROUNDED_TOP: [number, number, number, number] = [4, 4, 0, 0];
const GRID_BOTTOM = 32;
/** Eight names take two rows on a phone. */
const LEGEND_HEIGHT = 48;

interface Zone {
  name: string;
  color: string;
  km: (split: WeekZoneSplit) => number;
  percent: (split: WeekZoneSplit) => number;
}

const HR_ZONES: Zone[] = palette.hrZones.map((color, i) => ({
  name: `Z${i + 1}`,
  color,
  km: (split) => split.zoneKm[i],
  percent: (split) => split.zonePercents[i],
}));
const NO_HR: Zone = {
  name: 'no HR',
  color: palette.secondary,
  km: (split) => split.noHrKm,
  percent: (split) => split.noHrPercent,
};
/** Bottom to top: grey at the base, then rising intensity (030). */
const STACKED = [NO_HR, ...HR_ZONES];

/** Without a split (no LTHR) the whole week is one grey segment. */
function zoneKm(week: WeekTotal, zone: Zone): number {
  if (!week.zoneSplit) return zone === NO_HR ? week.distanceKm : 0;
  return zone.km(week.zoneSplit);
}

/**
 * "31 Aug – 6 Sep: 32.4 km · 4 runs", plus " (this week)" for the current week,
 * then "Z1 80% · Z3 15% · Z6 5%" (zones at 0% left out) when the week has a split.
 */
export function weekTooltipLines(week: WeekTotal): string[] {
  const first = `${week.label} – ${formatDayMonth(week.weekEnd)}: ${week.distanceKm.toFixed(1)} km · ${formatRuns(week.runCount)}`;
  const lines = [week.isCurrentWeek ? `${first} (this week)` : first];
  const split = week.zoneSplit;
  const shares = [...HR_ZONES, NO_HR]
    .map((zone) => ({ name: zone.name, percent: split ? zone.percent(split) : 0 }))
    .filter((share) => share.percent > 0)
    .map((share) => `${share.name} ${share.percent}%`);
  return shares.length ? [...lines, shares.join(' · ')] : lines;
}

function zoneSeries(weeks: WeekTotal[], zone: Zone): BarSeriesOption {
  return {
    type: 'bar',
    name: zone.name,
    stack: 'distance',
    barMaxWidth: BAR_MAX_WIDTH,
    itemStyle: { color: zone.color },
    data: weeks.map((week) => {
      const top = STACKED.filter((z) => zoneKm(week, z) > 0).at(-1);
      return {
        value: zoneKm(week, zone),
        itemStyle: { borderRadius: top === zone ? ROUNDED_TOP : 0 },
      };
    }),
  };
}

/** A transparent bar over the current week's stack, drawing only its outline. */
function currentWeekOutline(weeks: WeekTotal[]): BarSeriesOption {
  return {
    type: 'bar',
    name: 'This week',
    silent: true,
    barMaxWidth: BAR_MAX_WIDTH,
    // Set on the last bar series, ECharts applies it to all: the outline overlaps the stack.
    barGap: '-100%',
    itemStyle: {
      color: 'transparent',
      borderColor: palette.text,
      borderWidth: 1,
      borderRadius: ROUNDED_TOP,
    },
    data: weeks.map((week) => (week.isCurrentWeek ? week.distanceKm : null)),
  };
}

export function buildWeeklyDistanceOptions(weeks: WeekTotal[]): EChartsOption {
  const hasZones = weeks.some((week) => week.zoneSplit);
  return {
    ...baseChartStyle(),
    grid: {
      left: 48,
      right: 16,
      top: 40,
      bottom: hasZones ? GRID_BOTTOM + LEGEND_HEIGHT : GRID_BOTTOM,
    },
    tooltip: {
      ...tooltipStyle(),
      trigger: 'item',
      formatter: (params) =>
        weekTooltipLines(weeks[(params as { dataIndex: number }).dataIndex]).join('<br/>'),
    },
    ...(hasZones
      ? {
          legend: {
            bottom: 0,
            data: STACKED.map((zone) => zone.name),
            // A hidden segment would change the bar height.
            selectedMode: false,
            textStyle: { color: palette.textMuted },
          },
        }
      : {}),
    xAxis: { ...categoryAxisStyle(), type: 'category', data: weeks.map((week) => week.label) },
    yAxis: { ...valueAxisStyle(), type: 'value', name: 'km' },
    series: [...STACKED.map((zone) => zoneSeries(weeks, zone)), currentWeekOutline(weeks)],
  };
}
