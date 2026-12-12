import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ChartComponent } from '../../shared/chart/chart';
import { GraphRange, rangeSpan } from '../../shared/chart/graph-range';
import { withTouchZoom } from '../../shared/chart/touch-zoom';
import { dashboard, hrType, paceType, stubCharts } from '../../testing/dashboard-fixtures';
import { efficiencyFactor } from '../../testing/efficiency-factor-fixtures';
import { longRunDrift } from '../../testing/long-run-drift-fixtures';
import { trainingLoad } from '../../testing/training-load-fixtures';
import { normalizedVo2max, vo2max } from '../../testing/vo2max-fixtures';
import { wellness, wellnessDays } from '../../testing/wellness-fixtures';
import { EfficiencyFactorChart } from '../efficiency-factor/efficiency-factor-chart/efficiency-factor-chart';
import { LongRunDriftChart } from '../long-run-drift/long-run-drift-chart/long-run-drift-chart';
import { TrainingLoadChart } from '../training-load/training-load-chart/training-load-chart';
import { NormalizedVo2maxChart } from '../vo2max/normalized-vo2max-chart/normalized-vo2max-chart';
import { Vo2maxChart } from '../vo2max/vo2max-chart/vo2max-chart';
import { WellnessChart } from '../wellness/wellness-chart/wellness-chart';
import { buildEfficiencyFactorOptions } from '../efficiency-factor/efficiency-factor.options';
import { buildLongRunDriftOptions } from '../long-run-drift/long-run-drift.options';
import { buildHeartRateTrendOptions } from './chart-options/heart-rate-trend.options';
import { buildWorkoutPaceTrendOptions } from './chart-options/workout-pace.options';
import { HeartRateTrendChart } from './heart-rate-trend-chart/heart-rate-trend-chart';
import { WorkoutPaceComparisonChart } from './workout-pace-comparison-chart/workout-pace-comparison-chart';

interface Rendered {
  element: HTMLElement;
  /** What the (stubbed) chart got, or null when the card shows a text instead. */
  chart: { xAxis: Record<string, unknown>; series: { data: unknown[] }[]; label: string } | null;
}

/** Feature 028: each graph on a picked range. Charts are stubbed; their options are read back. */
describe('graph cards on a graph range', () => {
  beforeEach(() => stubCharts());

  function render<T>(component: Type<T>, inputs: Record<string, unknown>): Rendered {
    const fixture: ComponentFixture<T> = TestBed.createComponent(component);
    Object.entries(inputs).forEach(([name, value]) => fixture.componentRef.setInput(name, value));
    fixture.detectChanges();
    const instance = fixture.debugElement.query(By.directive(ChartComponent))?.componentInstance as
      ChartComponent | undefined;
    const options = instance?.options() as Rendered['chart'] | undefined;
    return {
      element: fixture.nativeElement as HTMLElement,
      chart: instance && options ? { ...options, label: instance.label() } : null,
    };
  }

  const span = (range: GraphRange, today: string) => rangeSpan(range, today);
  const categories = (rendered: Rendered) => (rendered.chart?.xAxis['data'] as unknown[]).length;

  describe('per-run time charts', () => {
    it('R2 - no span leaves the options unchanged', () => {
      const drift = longRunDrift();
      const built = [
        [buildHeartRateTrendOptions(hrType()), buildHeartRateTrendOptions(hrType(), null)],
        [buildWorkoutPaceTrendOptions(paceType()), buildWorkoutPaceTrendOptions(paceType(), null)],
        [
          buildLongRunDriftOptions(drift.points, drift.thresholds),
          buildLongRunDriftOptions(drift.points, drift.thresholds, null),
        ],
        [
          buildEfficiencyFactorOptions(efficiencyFactor().points),
          buildEfficiencyFactorOptions(efficiencyFactor().points, null),
        ],
      ];
      for (const [before, withNull] of built) {
        expect(withNull.xAxis).toEqual(before.xAxis);
        expect(withNull.series).toEqual(before.series);
        expect(withNull.xAxis).not.toHaveProperty('min');
        expect(withNull.xAxis).not.toHaveProperty('max');
      }
    });

    it('R8 - range options leave room for touch zoom', () => {
      const drift = longRunDrift();
      const thirty = span(30, '2026-10-31');
      for (const options of [
        buildHeartRateTrendOptions(hrType(), thirty),
        buildWorkoutPaceTrendOptions(paceType(), thirty),
        buildLongRunDriftOptions(drift.points, drift.thresholds, thirty),
        buildEfficiencyFactorOptions(efficiencyFactor().points, thirty),
      ]) {
        expect(options).not.toHaveProperty('dataZoom');
        expect(withTouchZoom(options, true)['dataZoom']).toHaveLength(1);
      }
    });

    it('R3 - per-run charts show only points in the period and the axis spans it', () => {
      const trend = dashboard().heartRateTrend;
      const hr = render(HeartRateTrendChart, { trend, range: 90 });
      expect(hr.chart?.series[0].data.length).toBe(1);
      expect(hr.chart?.xAxis).toEqual(
        expect.objectContaining({ min: '2026-08-01', max: '2026-10-29' }),
      );

      const comparison = dashboard().workoutPaceComparison;
      const pace = render(WorkoutPaceComparisonChart, { comparison, range: 30 });
      expect(pace.chart?.xAxis).toEqual(
        expect.objectContaining({ min: '2026-09-30', max: '2026-10-29' }),
      );
      const pacePoints = pace.chart?.series.slice(1).reduce((sum, s) => sum + s.data.length, 0);
      expect(pacePoints).toBe(2);

      const drift = longRunDrift();
      const driftChart = render(LongRunDriftChart, {
        points: drift.points,
        thresholds: drift.thresholds,
        span: span(60, drift.windowEnd),
      });
      expect(driftChart.chart?.series[0].data.length).toBe(2);
      expect(driftChart.chart?.xAxis).toEqual(
        expect.objectContaining({ min: '2026-09-02', max: '2026-10-31' }),
      );
      expect(driftChart.chart?.label).toBe('Heart-rate drift per long run, last 60 days');

      const ef = efficiencyFactor();
      const efChart = render(EfficiencyFactorChart, {
        points: ef.points,
        span: span(30, ef.windowEnd),
      });
      expect(efChart.chart?.xAxis).toEqual(
        expect.objectContaining({ min: '2026-10-02', max: '2026-10-31' }),
      );
    });

    it('R7 - one point still spans the whole period', () => {
      const drift = longRunDrift();
      const rendered = render(LongRunDriftChart, {
        points: drift.points,
        thresholds: drift.thresholds,
        span: span(30, drift.windowEnd),
      });
      expect(rendered.chart?.series[0].data.length).toBe(1);
      expect(rendered.chart?.xAxis).toEqual(
        expect.objectContaining({ min: '2026-10-02', max: '2026-10-31' }),
      );
    });

    it('R6 / R7 - HR card shows the no-data text and keeps its trend note and counts', () => {
      const { element, chart } = render(HeartRateTrendChart, {
        trend: dashboard().heartRateTrend,
        range: 30,
      });
      expect(chart).toBeNull();
      expect(element.textContent).toContain('No data in the last 30 days');
      expect(element.textContent).toContain('Trend: −8.0 bpm over the period (lower = fitter)');
      expect(element.querySelector('option')?.textContent).toContain(`(${hrType().runCount} runs)`);
    });

    it('R7 - HR card empty state wins over the range', () => {
      const trend = {
        ...dashboard().heartRateTrend,
        types: [hrType({ hasEnoughData: false, trend: null })],
      };
      const { element } = render(HeartRateTrendChart, { trend, range: 30 });
      expect(element.textContent).toContain('Not enough data for a comparison yet');
      expect(element.textContent).not.toContain('No data in the last');
    });

    it('R7 - efficiency factor shows the no-data text when the period is empty', () => {
      const ef = efficiencyFactor();
      const { element, chart } = render(EfficiencyFactorChart, {
        points: ef.points.filter((point) => point.date < '2026-10-02'),
        span: span(30, ef.windowEnd),
      });
      expect(chart).toBeNull();
      expect(element.textContent).toContain('No data in the last 30 days');
    });

    it('R6 / R7 - pace card shows the no-data text and keeps its 30-day summary', () => {
      const comparison = {
        ...dashboard().workoutPaceComparison,
        types: [
          paceType({
            points: [{ date: '2026-06-01', repPaceSecondsPerKm: 260, treadmill: false }],
          }),
        ],
      };
      const { element, chart } = render(WorkoutPaceComparisonChart, { comparison, range: 30 });
      expect(chart).toBeNull();
      expect(element.textContent).toContain('No data in the last 30 days');
      expect(element.textContent).toContain('Last 30 days vs previous 30 days');
    });
  });

  describe('per-day and per-week charts', () => {
    it('R2 / R5 - wellness shows 84 days on Default, 30 or 90 on a range', () => {
      const data = wellness();
      expect(categories(render(WellnessChart, { wellness: data }))).toBe(84);
      expect(
        categories(render(WellnessChart, { wellness: data, span: span(30, data.windowEnd) })),
      ).toBe(30);
      const ninety = render(WellnessChart, { wellness: data, span: span(90, data.windowEnd) });
      expect(categories(ninety)).toBe(90);
      expect(ninety.chart?.label).toBe(
        'Resting heart rate and HRV per day with 7-day baselines, last 90 days',
      );
    });

    it('R7 - wellness shows the no-data text when the period has no readings', () => {
      const days = wellnessDays().map((day, index) =>
        index >= 60 ? { ...day, restingHrBpm: null, hrvMs: null } : day,
      );
      const data = wellness({ days });
      const { element, chart } = render(WellnessChart, {
        wellness: data,
        span: span(30, data.windowEnd),
      });
      expect(chart).toBeNull();
      expect(element.textContent).toContain('No data in the last 30 days');
    });

    it('R3 - training load shows one entry per day of the period', () => {
      const load = trainingLoad();
      const rendered = render(TrainingLoadChart, { load, span: span(60, load.windowEnd) });
      expect(categories(rendered)).toBe(60);
      expect(rendered.chart?.label).toBe(
        'Training load: fitness, fatigue and form per day, last 60 days',
      );
      expect(categories(render(TrainingLoadChart, { load }))).toBe(load.days.length);
    });

    it('R3 - VO2max shows the weeks overlapping the period', () => {
      const data = vo2max();
      const rendered = render(Vo2maxChart, { weeks: data.weeks, span: span(30, data.windowEnd) });
      expect(categories(rendered)).toBe(5);
      expect(rendered.chart?.label).toBe('VO2max per week, last 30 days');
      const normalized = normalizedVo2max();
      const normalizedChart = render(NormalizedVo2maxChart, {
        weeks: normalized.weeks,
        span: span(30, normalized.windowEnd),
      });
      expect(categories(normalizedChart)).toBe(5);
      expect(normalizedChart.chart?.label).toBe('Normalized VO2max per week, last 30 days');
    });

    it('R7 - VO2max shows the no-data text when the period has no estimate', () => {
      const data = vo2max();
      const weeks = data.weeks.map((week, index) =>
        index >= 20 ? { ...week, vo2max: null } : week,
      );
      const { element, chart } = render(Vo2maxChart, { weeks, span: span(30, data.windowEnd) });
      expect(chart).toBeNull();
      expect(element.textContent).toContain('No data in the last 30 days');

      const normalized = normalizedVo2max();
      const normalizedWeeks = normalized.weeks.map((week, index) =>
        index >= 20 ? { ...week, vo2max: null } : week,
      );
      const normalizedChart = render(NormalizedVo2maxChart, {
        weeks: normalizedWeeks,
        span: span(30, normalized.windowEnd),
      });
      expect(normalizedChart.chart).toBeNull();
      expect(normalizedChart.element.textContent).toContain('No data in the last 30 days');
    });
  });
});
