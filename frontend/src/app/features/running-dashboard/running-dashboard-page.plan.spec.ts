import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { dashboard, stubCharts } from '../../testing/dashboard-fixtures';
import { trainingPlan } from '../../testing/training-plan-fixtures';
import {
  stubTrainingLoadSection,
  stubRaceDayFormSection,
  stubLongRunDriftSection,
  stubEfficiencyFactorSection,
  stubVo2maxSection,
  stubMarathonPaceSection,
  stubRingsSection,
  stubWellnessSection,
  stubWeeklySummaryBell,
} from '../../testing/section-stubs';
import { SyncStoreStub, stubSyncStore } from '../../testing/sync-store-stub';
import { stubRunWeather } from '../../testing/run-weather-stub';
import { RunningDashboardPage } from './running-dashboard-page';

describe('RunningDashboardPage with the marathon build section', () => {
  let fixture: ComponentFixture<RunningDashboardPage>;
  let http: HttpTestingController;
  let sync: SyncStoreStub;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    stubRunWeather();
    stubCharts();
    stubVo2maxSection();
    stubEfficiencyFactorSection();
    stubLongRunDriftSection();
    stubWellnessSection();
    stubRingsSection();
    sync = stubSyncStore();
    stubWeeklySummaryBell();
    stubTrainingLoadSection();
    stubMarathonPaceSection();
    stubRaceDayFormSection();
    fixture = TestBed.createComponent(RunningDashboardPage);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  const element = () => fixture.nativeElement as HTMLElement;
  const text = () => element().textContent ?? '';

  it('004 R9 - plan loads in parallel with the dashboard', () => {
    const dashboardRequest = http.expectOne('/api/dashboard/running');
    const planRequest = http.expectOne('/api/training-plan');
    expect([dashboardRequest.request.method, planRequest.request.method]).toEqual(['GET', 'GET']);

    dashboardRequest.flush(dashboard());
    planRequest.flush(trainingPlan());
    fixture.detectChanges();
    const order = Array.from(element().children).map((child) => child.tagName.toLowerCase());
    // 028 AC1.1: the graph range toggle sits right under the header.
    // 020 AC8.1: then the rings; headline tiles and weekly distance follow.
    expect(order.slice(0, 6)).toEqual([
      'header',
      'div',
      'app-rings-section',
      'app-sync-banner',
      'app-headline-tiles',
      'div',
    ]);
    // 017 AC11.1 / 023 AC1.1: menu first (no page heading), then the actions with the bell.
    const header = Array.from(element().querySelector('header')?.children ?? []);
    expect(header.map((child) => child.tagName.toLowerCase())).toEqual(['div', 'div']);
    expect(Array.from(header[0].children).map((child) => child.tagName.toLowerCase())).toEqual([
      'app-nav-menu',
    ]);
    expect(header[1].querySelector('app-weekly-summary-bell')).not.toBeNull();
    expect(order.indexOf('app-headline-tiles')).toBeLessThan(
      order.indexOf('app-calendar-like-build'),
    );
    http.verify();
  });

  it('004 R9 - build calendar card is last and the plan is requested once', () => {
    http.expectOne('/api/dashboard/running').flush(dashboard());
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.detectChanges();
    http.verify();

    const last = element().lastElementChild;
    expect(last?.tagName.toLowerCase()).toBe('app-build-calendar-section');
    const paceChart = element().querySelector('app-workout-pace-comparison-chart');
    expect(
      paceChart && last
        ? paceChart.compareDocumentPosition(last) & Node.DOCUMENT_POSITION_FOLLOWING
        : 0,
    ).toBeTruthy();
  });

  it('004 R11 - paces in the calendar card, without plan notes (010 R10)', () => {
    http.expectOne('/api/dashboard/running').flush(dashboard());
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.detectChanges();

    const bottom = element().querySelector('app-build-calendar-section');
    expect(bottom?.querySelector('h2')?.textContent).toBe('Build calendar');
    const bottomParts = Array.from(
      bottom?.querySelectorAll('app-target-paces, app-build-calendar') ?? [],
    ).map((el) => el.tagName.toLowerCase());
    expect(bottomParts).toEqual(['app-target-paces', 'app-build-calendar']);
    expect(bottom?.textContent).not.toContain('Plan notes');

    const top = element().querySelector('app-calendar-like-build');
    expect(top?.querySelector('app-target-paces, app-build-calendar')).toBeNull();
    expect(top?.querySelector('[role="progressbar"]')).not.toBeNull();
  });

  it('004 R13 - single retry button on error', () => {
    const bottom = () => element().querySelector('app-build-calendar-section');
    expect(bottom()?.children.length).toBe(0);
    http
      .expectOne('/api/training-plan')
      .flush(
        { error: 'training_plan_invalid', message: 'WEEK 3: VOLUME row missing' },
        { status: 422, statusText: 'Error' },
      );
    fixture.detectChanges();
    expect(bottom()?.children.length).toBe(0);
    expect(element().querySelectorAll('button.retry').length).toBe(1);
  });

  it('moves today on after a sync, in a tab that stayed open overnight', () => {
    const planWithToday = (today: string) => {
      const plan = trainingPlan();
      const weeks = plan.weeks.map((week) => ({
        ...week,
        days: week.days.map((day) => ({ ...day, isToday: day.date === today })),
      }));
      return { ...plan, weeks };
    };
    const today = () => element().querySelector('.day.today .date')?.textContent;
    http.expectOne('/api/training-plan').flush(planWithToday('2026-10-31'));
    fixture.detectChanges();
    expect(today()).toBe('Sat 31 Oct');

    sync.finish();
    fixture.detectChanges();
    const reload = http.expectOne('/api/training-plan');
    expect(today()).toBe('Sat 31 Oct');
    reload.flush(planWithToday('2026-11-01'));
    fixture.detectChanges();
    expect(today()).toBe('Sun 1 Nov');
  });

  it('004 R16 - a new visit loads the plan again', () => {
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.destroy();
    const again = TestBed.createComponent(RunningDashboardPage);
    again.detectChanges();
    http.expectOne('/api/training-plan');
  });

  it('004 R9 - plan error does not affect running dashboard', () => {
    http
      .expectOne('/api/training-plan')
      .flush(
        { error: 'training_plan_unavailable', message: 'x' },
        { status: 503, statusText: 'Error' },
      );
    http.expectOne('/api/dashboard/running').flush(dashboard());
    fixture.detectChanges();
    expect(text()).toContain("Couldn't read your training plan file.");
    expect(text()).toContain('Weekly distance');
    expect(text()).not.toContain("Couldn't load your dashboard.");
  });

  it('004 R9 - dashboard error does not affect plan', () => {
    http
      .expectOne('/api/dashboard/running')
      .flush(null, { status: 500, statusText: 'Server Error' });
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.detectChanges();
    expect(text()).toContain("Couldn't load your dashboard.");
    expect(element().querySelector('[role="progressbar"]')).not.toBeNull();
  });

  it('004 R9 - dashboard still loading while plan renders', () => {
    http.expectOne('/api/training-plan').flush(trainingPlan());
    fixture.detectChanges();
    expect(text()).toContain('Loading your runs…');
    expect(element().querySelector('[role="progressbar"]')).not.toBeNull();
  });
});
