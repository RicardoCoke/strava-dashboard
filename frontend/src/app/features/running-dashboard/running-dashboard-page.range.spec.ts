import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { RunningDashboardResponse } from '../../core/api/running-dashboard.models';
import { dashboard, hrType, paceType, stubCharts } from '../../testing/dashboard-fixtures';
import { stubRunWeather } from '../../testing/run-weather-stub';
import {
  stubEfficiencyFactorSection,
  stubLongRunDriftSection,
  stubMarathonPaceSection,
  stubRaceDayFormSection,
  stubRingsSection,
  stubTrainingLoadSection,
  stubVo2maxSection,
  stubWeeklySummaryBell,
  stubWellnessSection,
} from '../../testing/section-stubs';
import { stubSyncStore } from '../../testing/sync-store-stub';
import { trainingPlan } from '../../testing/training-plan-fixtures';
import { HeartRateTrendChart } from './heart-rate-trend-chart/heart-rate-trend-chart';
import { RunningDashboardPage } from './running-dashboard-page';
import { WeeklyDistanceChart } from './weekly-distance-chart/weekly-distance-chart';
import { WorkoutPaceComparisonChart } from './workout-pace-comparison-chart/workout-pace-comparison-chart';

/** Feature 028: the graph range toggle on the dashboard. The section cards are stubbed to inert tags. */
describe('RunningDashboardPage graph range', () => {
  let fixture: ComponentFixture<RunningDashboardPage>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    stubRunWeather();
    stubCharts();
    stubRaceDayFormSection();
    stubVo2maxSection();
    stubEfficiencyFactorSection();
    stubLongRunDriftSection();
    stubTrainingLoadSection();
    stubWellnessSection();
    stubRingsSection();
    stubSyncStore();
    stubWeeklySummaryBell();
    stubMarathonPaceSection();
    fixture = TestBed.createComponent(RunningDashboardPage);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  const element = () => fixture.nativeElement as HTMLElement;
  const group = () => element().querySelector('[role="group"][aria-label="Graph range"]');
  const buttons = () => Array.from(group()?.querySelectorAll('button') ?? []);
  const pressed = () => buttons().map((button) => button.getAttribute('aria-pressed'));

  function load(data: RunningDashboardResponse = dashboard()): void {
    http.expectOne('/api/dashboard/running').flush(data);
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.detectChanges();
  }

  function pick(label: string): void {
    buttons()
      .find((button) => button.textContent?.trim() === label)
      ?.click();
    fixture.detectChanges();
  }

  /** The range a stubbed section tag received as a DOM property. */
  const tagRange = (tag: string) =>
    (element().querySelector(tag) as unknown as { range?: unknown } | null)?.range;

  it('R1 - shows Default, 30, 60, 90 with Default pressed', () => {
    expect(element().children[1]).toBe(group());
    expect(buttons().map((button) => button.textContent?.trim())).toEqual([
      'Default',
      '30',
      '60',
      '90',
    ]);
    expect(buttons().every((button) => button.type === 'button')).toBe(true);
    expect(pressed()).toEqual(['true', 'false', 'false', 'false']);
    load();
    expect(element().children[1]).toBe(group());
  });

  it('R1 - pressing a range marks only that one pressed and moves it first', () => {
    load();
    pick('60');
    expect(buttons().map((button) => button.textContent?.trim())).toEqual([
      '60',
      'Default',
      '30',
      '90',
    ]);
    expect(pressed()).toEqual(['true', 'false', 'false', 'false']);
  });

  it('R1 - a keyboard pick keeps focus on the moved button', async () => {
    load();
    const sixty = buttons().find((button) => button.textContent?.trim() === '60');
    sixty?.focus();
    sixty?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(document.activeElement).toBe(sixty);
  });

  it('R1 - a new page starts on Default and nothing is stored', () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    load();
    pick('90');
    expect(setItem).not.toHaveBeenCalled();
    fixture.destroy();
    fixture = TestBed.createComponent(RunningDashboardPage);
    fixture.detectChanges();
    expect(pressed()).toEqual(['true', 'false', 'false', 'false']);
  });

  it('R3 - one click passes the range to all eight graphs', () => {
    load();
    pick('30');
    const range = (type: unknown) =>
      (
        fixture.debugElement.query(By.directive(type as never)).componentInstance as {
          range: () => unknown;
        }
      ).range();
    expect(range(WeeklyDistanceChart)).toBe(30);
    expect(range(HeartRateTrendChart)).toBe(30);
    expect(range(WorkoutPaceComparisonChart)).toBe(30);
    for (const tag of [
      'app-long-run-drift-section',
      'app-efficiency-factor-section',
      'app-training-load-section',
      'app-wellness-section',
      'app-vo2max-section',
    ]) {
      expect(tagRange(tag)).toBe(30);
    }
    for (const tag of [
      'app-race-day-form-section',
      'app-marathon-pace-section',
      'app-rings-section',
    ]) {
      expect(tagRange(tag)).toBeUndefined();
    }
  });

  it('R6 - picking a range sends no request', () => {
    load();
    ['30', '60', '90', 'Default'].forEach(pick);
    http.verify();
  });

  it('R2 - back to Default restores every chart', () => {
    load();
    const labels = () =>
      Array.from(element().querySelectorAll('.chart-stub')).map((chart) =>
        chart.getAttribute('aria-label'),
      );
    const before = labels();
    pick('30');
    expect(labels()).toContain('Running kilometres per week, last 30 days');
    pick('Default');
    expect(labels()).toEqual(before);
    expect(labels()).toContain('Running kilometres per week, last 9 weeks');
    for (const tag of [
      'app-long-run-drift-section',
      'app-wellness-section',
      'app-vo2max-section',
    ]) {
      expect(tagRange(tag)).toBe('default');
    }
  });

  it('R8 - type pickers keep their choice across ranges', () => {
    const data = dashboard();
    load({
      ...data,
      heartRateTrend: {
        ...data.heartRateTrend,
        types: [hrType(), hrType({ typeKey: 'long', label: 'Long runs', kind: 'long' })],
      },
      workoutPaceComparison: {
        ...data.workoutPaceComparison,
        types: [paceType(), paceType({ typeKey: 'easy', label: 'Easy runs' })],
      },
    });
    const select = (card: string) => element().querySelector<HTMLSelectElement>(`${card} select`);
    const choose = (card: string, value: string) => {
      const picker = select(card);
      if (picker) {
        picker.value = value;
        picker.dispatchEvent(new Event('change'));
      }
    };
    choose('app-heart-rate-trend-chart', 'long');
    choose('app-workout-pace-comparison-chart', 'easy');
    fixture.detectChanges();
    pick('30');
    pick('Default');
    expect(select('app-heart-rate-trend-chart')?.value).toBe('long');
    expect(select('app-workout-pace-comparison-chart')?.value).toBe('easy');
  });
});
