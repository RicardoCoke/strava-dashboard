import {
  CalendarResponse,
  CalendarRun,
  CalendarWeek,
  WeekKind,
  ZoneSeconds,
} from '../../core/api/calendar.models';
import { RunWeatherDay } from '../../core/api/run-weather.models';
import { formatDayMonth, formatShortDate } from '../../shared/format/dates';
import { formatRaceTime } from '../../shared/format/duration';
import { formatOneDecimal, formatSignedOneDecimal } from '../../shared/format/numbers';
import { formatPace } from '../../shared/format/pace';
import { WeatherCell, weatherCell } from '../../shared/weather-icon/weather-icon';

// All texts the calendar templates show (031). Pure, so they're unit-tested without a component.

const DASH = '—';

export interface ZoneSegment {
  zone: keyof ZoneSeconds;
  seconds: number;
}

export interface ZoneBar {
  segments: ZoneSegment[];
  label: string;
}

export interface RunCardView {
  id: number;
  timeText: string;
  kmText: string;
  hrText: string;
  paceText: string;
  gapText: string | null;
  loadText: string;
  zoneBar: ZoneBar | null;
  name: string;
}

export interface WeatherView extends WeatherCell {
  tempText: string | null;
  windText: string | null;
  windLabel: string | null;
  /** Degrees to rotate an up-pointing arrow so it points downwind; null without a direction. */
  arrowDeg: number | null;
}

export interface DayView {
  date: string;
  dateText: string;
  isToday: boolean;
  runs: RunCardView[];
  weather: WeatherView | null;
}

export interface SummaryItem {
  label: string;
  value: string;
  warning: boolean;
}

export interface CalendarWeekRow {
  weekStart: string;
  kind: WeekKind;
  label: string;
  tag: string | null;
  /** Null for next week, which has no totals. */
  summary: SummaryItem[] | null;
  days: DayView[];
}

const TAGS: Record<WeekKind, string | null> = {
  next: 'Next week',
  current: 'This week',
  past: null,
};

function orDash<T>(value: T | null, format: (value: T) => string): string {
  return value === null ? DASH : format(value);
}

/** 12 → "+12%", -5 → "-5%", 0 → "0%", null → "—". */
export function rampText(percent: number | null): string {
  return orDash(percent, (p) => (p > 0 ? `+${p}%` : `${p}%`));
}

export function weekSummary(week: CalendarWeek): SummaryItem[] | null {
  const totals = week.totals;
  if (!totals) {
    return null;
  }
  const item = (label: string, value: string, warning = false): SummaryItem => ({
    label,
    value,
    warning,
  });
  return [
    item('Time', formatRaceTime(totals.movingTimeSeconds)),
    item('Distance', `${formatOneDecimal(totals.distanceKm)} km`),
    item('Load', orDash(totals.load, formatOneDecimal)),
    item(
      'Elevation',
      orDash(totals.elevationGainMeters, (m) => `${m} m`),
    ),
    item('Fitness', orDash(totals.fitness, formatOneDecimal)),
    item('Fatigue', orDash(totals.fatigue, formatOneDecimal)),
    item('Form', orDash(totals.form, formatSignedOneDecimal)),
    item('Ramp', rampText(totals.rampPercent), totals.rampWarning),
    item('Zone mix', totals.zoneMix ?? DASH),
  ];
}

export function zoneBar(zones: ZoneSeconds | null): ZoneBar | null {
  if (!zones || zones.easy + zones.subt + zones.hard <= 0) {
    return null;
  }
  const minutes = (seconds: number) => `${Math.round(seconds / 60)} min`;
  return {
    segments: (['easy', 'subt', 'hard'] as const).map((zone) => ({ zone, seconds: zones[zone] })),
    label: `Time in zones: easy ${minutes(zones.easy)}, subT ${minutes(zones.subt)}, hard ${minutes(zones.hard)}`,
  };
}

export function runCard(run: CalendarRun): RunCardView {
  return {
    id: run.id,
    timeText: orDash(run.movingTimeSeconds, formatRaceTime),
    kmText: `${formatOneDecimal(run.distanceKm)} km`,
    hrText: `${orDash(run.averageHeartRateBpm, String)} bpm`,
    paceText: `${orDash(run.paceSecondsPerKm, formatPace)} /km`,
    gapText: run.gapSecondsPerKm === null ? null : `GAP ${formatPace(run.gapSecondsPerKm)} /km`,
    loadText: `Load ${orDash(run.load, formatOneDecimal)}`,
    zoneBar: zoneBar(run.zoneSeconds),
    name: run.name.trim() === '' ? 'Run' : run.name,
  };
}

export function dayWeather(day: RunWeatherDay | undefined): WeatherView | null {
  if (!day) {
    return null;
  }
  const wind = day.windKmh;
  return {
    ...weatherCell(day),
    tempText:
      day.tempMinC === null || day.tempMaxC === null ? null : `${day.tempMinC}–${day.tempMaxC}°C`,
    windText: wind === null ? null : `${wind} km/h`,
    windLabel:
      wind === null
        ? null
        : `Wind up to ${wind} km/h${day.windFrom ? ` from ${day.windFrom}` : ''}`,
    arrowDeg: wind === null || day.windFromDeg === null ? null : (day.windFromDeg + 180) % 360,
  };
}

export function calendarRows(data: CalendarResponse, weather: RunWeatherDay[]): CalendarWeekRow[] {
  const byDate = new Map(weather.map((day) => [day.date, day]));
  return data.weeks.map((week) => ({
    weekStart: week.weekStart,
    kind: week.kind,
    label: `${formatDayMonth(week.weekStart)} – ${formatDayMonth(week.weekEnd)}`,
    tag: TAGS[week.kind],
    summary: weekSummary(week),
    days: week.days.map((day) => ({
      date: day.date,
      dateText: formatShortDate(day.date),
      isToday: day.isToday,
      runs: day.runs.map(runCard),
      weather: dayWeather(byDate.get(day.date)),
    })),
  }));
}
