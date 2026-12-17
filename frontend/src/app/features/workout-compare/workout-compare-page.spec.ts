import { Component } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  TestRequest,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { WorkoutCompareResponse } from '../../core/api/workout-compare.models';
import { personInterceptor } from '../../core/interceptors/person.interceptor';
import { PersonStore } from '../../core/person/person.store';
import { SyncStore } from '../../core/sync/sync.store';
import { ChartComponent } from '../../shared/chart/chart';
import { stubCharts } from '../../testing/dashboard-fixtures';
import { openInApp } from '../../testing/open-in-app';
import { SyncStoreStub } from '../../testing/sync-store-stub';
import {
  COMPARE_RUNS,
  PIECES,
  comparison,
  kmComparison,
} from '../../testing/workout-compare-fixtures';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { WorkoutComparePage } from './workout-compare-page';
import { DRIFT_FOOTNOTE, PIECES_CAVEAT } from './workout-compare.view';

@Component({ selector: 'app-weekly-summary-bell', template: '' })
class BellStub {}

const RUNS = '/api/workout-compare/runs';
const COMPARE = '/api/workout-compare';

describe('WorkoutComparePage', () => {
  let http: HttpTestingController;
  let sync: SyncStoreStub;

  beforeEach(() => {
    localStorage.clear();
    sync = new SyncStoreStub();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([personInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    TestBed.overrideComponent(WorkoutComparePage, {
      remove: { imports: [WeeklySummaryBell] },
      add: { imports: [BellStub] },
    });
    TestBed.overrideComponent(WorkoutComparePage, {
      set: { providers: [{ provide: SyncStore, useValue: sync }] },
    });
    stubCharts();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  describe('page', () => {
    let fixture: ComponentFixture<WorkoutComparePage>;

    beforeEach(() => {
      fixture = TestBed.createComponent(WorkoutComparePage);
      fixture.detectChanges();
    });

    const el = () => fixture.nativeElement as HTMLElement;
    const text = (root: Element | null = el()) =>
      root?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
    const filterButtons = () =>
      Array.from(el().querySelectorAll<HTMLButtonElement>('[aria-label="Run type"] button'));
    const buttons = (group: string) =>
      Array.from(el().querySelectorAll<HTMLButtonElement>(`[aria-label="${group}"] button`));
    const pressed = (group: string) =>
      buttons(group).map((button) => [text(button), button.getAttribute('aria-pressed')]);
    const press = (group: string, index: number) => {
      buttons(group)[index].click();
      fixture.detectChanges();
    };
    const chartLabel = () => el().querySelector('.chart-stub')?.getAttribute('aria-label');
    const boxes = () => Array.from(el().querySelectorAll<HTMLInputElement>('.row input'));
    const compareArea = () => el().querySelector('.compare');
    const texts = (root: Element | null, selector: string) =>
      Array.from(root?.querySelectorAll(selector) ?? []).map((node) => text(node));

    function runsRequest(type = 'all'): TestRequest {
      const request = http.expectOne((r) => r.url === RUNS);
      expect(request.request.params.get('type')).toBe(type);
      return request;
    }

    function respondRuns(type = 'all', body: object = { runs: COMPARE_RUNS }, status = 200): void {
      runsRequest(type).flush(body, { status, statusText: 'x' });
      fixture.detectChanges();
    }

    function check(index: number): void {
      boxes()[index].click();
      fixture.detectChanges();
    }

    function compareRequest(): TestRequest {
      return http.expectOne((r) => r.url === COMPARE);
    }

    function loadComparison(body: WorkoutCompareResponse = comparison()): void {
      respondRuns();
      check(0);
      check(1);
      compareRequest().flush(body);
      fixture.detectChanges();
    }

    /** Picks the second run again, so the pair is compared anew. */
    function reselect(data: WorkoutCompareResponse): void {
      check(1);
      check(1);
      compareRequest().flush(data);
      fixture.detectChanges();
    }

    it('R2 - getRuns and compare call the endpoints with params', () => {
      const list = runsRequest();
      expect(list.request.method).toBe('GET');
      expect(list.request.urlWithParams).toBe('/api/workout-compare/runs?type=all');
      list.flush({ runs: COMPARE_RUNS });
      fixture.detectChanges();
      check(0);
      check(1);
      const request = compareRequest();
      expect(request.request.method).toBe('GET');
      expect(request.request.urlWithParams).toBe('/api/workout-compare?a=2&b=1');
      request.flush(comparison());
    });

    it('R1 - header, filter, list and compare area in order', () => {
      respondRuns();
      const header = el().querySelector('header');
      expect(
        Array.from(
          header?.querySelectorAll(
            'app-nav-menu, h1, app-person-switch, app-weekly-summary-bell',
          ) ?? [],
        ).map((n) => n.tagName.toLowerCase()),
      ).toEqual(['app-nav-menu', 'h1', 'app-person-switch', 'app-weekly-summary-bell']);
      expect(text(el().querySelector('h1'))).toBe('Compare');
      const order = Array.from(
        el().querySelectorAll('header, [aria-label="Run type"], .run-list, .compare'),
      );
      expect(order.map((n) => n.getAttribute('aria-label') ?? n.tagName.toLowerCase())).toEqual([
        'header',
        'Run type',
        'Runs',
        'Comparison',
      ]);
      expect(sync.started).toBe(true);
    });

    it('R3 - filter defaults to all and clears selection on change', () => {
      expect(filterButtons().map((b) => [text(b), b.getAttribute('aria-pressed')])).toEqual([
        ['All', 'true'],
        ['Workouts', 'false'],
        ['Long', 'false'],
        ['Easy', 'false'],
      ]);
      respondRuns();
      check(0);
      check(1);
      const pending = compareRequest();

      filterButtons()[1].click();
      fixture.detectChanges();
      expect(pending.cancelled).toBe(true);
      expect(text(el().querySelector('.run-list [role="status"]'))).toBe('Loading runs…');
      expect(text(compareArea())).toBe('Pick two runs to compare.');
      const workouts = runsRequest('workouts');

      filterButtons()[2].click();
      fixture.detectChanges();
      expect(workouts.cancelled).toBe(true);
      respondRuns('long', { runs: [COMPARE_RUNS[1]] });
      expect(filterButtons()[2].getAttribute('aria-pressed')).toBe('true');
      expect(boxes().length).toBe(1);
      expect(boxes()[0].checked).toBe(false);
    });

    it('R3 - row text, name and treadmill tag', () => {
      respondRuns();
      const rows = Array.from(el().querySelectorAll('.row'));
      expect(text(rows[0].querySelector('.row-body > span'))).toBe(
        'Tue 24 Nov · 8x3min · 10.1 km · 5:06 /km',
      );
      expect(text(rows[0].querySelector('.row-name'))).toBe('8x3min hills');
      expect(rows[0].querySelector('.tag')).toBeNull();
      expect(text(rows[2].querySelector('.tag'))).toBe('Treadmill');
      expect(rows[2].querySelector('.row-name')).toBeNull();
    });

    it('R3 - third pick replaces the first and two picks request a comparison', () => {
      respondRuns();
      check(0);
      expect(text(compareArea())).toBe('Pick one more run to compare.');
      http.expectNone((r) => r.url === COMPARE);

      check(1);
      const first = compareRequest();
      expect(first.request.urlWithParams).toBe('/api/workout-compare?a=2&b=1');

      check(2);
      expect(first.cancelled).toBe(true);
      expect(boxes().map((box) => box.checked)).toEqual([false, true, true]);
      expect(el().querySelector('.row.selected')).toBe(el().querySelectorAll('.row')[1]);
      compareRequest().flush(comparison());
    });

    it('R3 - list loading, error with retry, empty and normal', () => {
      expect(text(el().querySelector('.run-list'))).toBe('Loading runs…');
      respondRuns('all', {}, 500);
      expect(texts(el(), '.run-list [role="alert"] p, .run-list .retry')).toEqual([
        "Couldn't load runs.",
        'Retry',
      ]);

      (el().querySelector('.run-list .retry') as HTMLButtonElement).click();
      fixture.detectChanges();
      respondRuns('all', { unexpected: true });
      expect(el().querySelector('.run-list [role="alert"]')).not.toBeNull();

      (el().querySelector('.run-list .retry') as HTMLButtonElement).click();
      fixture.detectChanges();
      respondRuns('all', { runs: [] });
      expect(text(el().querySelector('.run-list'))).toBe('No runs yet.');

      filterButtons()[3].click();
      fixture.detectChanges();
      respondRuns('easy', { runs: [] });
      expect(text(el().querySelector('.run-list'))).toBe('No easy runs yet.');
    });

    it('R1 - reloads list quietly when dataVersion changes', () => {
      respondRuns();
      check(0);

      sync.finish();
      fixture.detectChanges();
      expect(boxes().length).toBe(3);
      runsRequest().flush({ runs: [...COMPARE_RUNS, { ...COMPARE_RUNS[0], id: 9 }] });
      fixture.detectChanges();
      expect(boxes().length).toBe(4);
      expect(boxes()[0].checked).toBe(true);

      sync.finish();
      fixture.detectChanges();
      runsRequest().flush({}, { status: 500, statusText: 'x' });
      fixture.detectChanges();
      expect(boxes().length).toBe(4);
      expect(text(compareArea())).toBe('Pick one more run to compare.');
    });

    it('R4 - comparison loading, error with retry and normal', () => {
      respondRuns();
      check(0);
      check(1);
      expect(text(compareArea())).toBe('Loading comparison…');
      compareRequest().flush({}, { status: 404, statusText: 'x' });
      fixture.detectChanges();
      expect(texts(compareArea(), '[role="alert"] p, .retry')).toEqual([
        "Couldn't load the comparison.",
        'Retry',
      ]);

      (compareArea()?.querySelector('.retry') as HTMLButtonElement).click();
      fixture.detectChanges();
      const retry = compareRequest();
      expect(retry.request.urlWithParams).toBe('/api/workout-compare?a=2&b=1');
      retry.flush(
        kmComparison({
          resolution: 'splits',
          coarse: { reason: 'noDetailFile', runId: 2, retryAfter: null },
        }),
      );
      fixture.detectChanges();
      expect(text(compareArea()?.querySelector('.coarse') ?? null)).toBe(
        'Showing per-km splits, which are coarser than second-by-second data: Garmin Connect has no detailed data for the Later · 24 Nov run.',
      );
      expect(el().querySelector('.chart-stub')).not.toBeNull();
    });

    it('035 R10 - opens on intervals only when available', () => {
      loadComparison();
      expect(pressed('Chart view')).toEqual([
        ['Whole run', 'false'],
        ['Intervals only', 'true'],
      ]);
      expect(pressed('Chart x-axis')).toEqual([
        ['Distance', 'false'],
        ['Time', 'true'],
      ]);
      expect(chartLabel()).toBe(
        'Pace, power, heart rate and cadence of two runs by time, intervals only',
      );

      press('Chart view', 0);
      press('Chart x-axis', 0);
      expect(chartLabel()).toBe('Pace, power, heart rate and cadence of two runs by distance');
      expect(el().querySelectorAll('.table-card tbody tr').length).toBe(3);
      http.expectNone(() => true);

      // Decided again for the next pair.
      reselect(comparison());
      expect(chartLabel()).toContain('by time, intervals only');
    });

    it('035 R10 - disabled switch says why', () => {
      loadComparison(kmComparison());
      expect(buttons('Chart view')[1].disabled).toBe(true);
      expect(pressed('Chart view')[0]).toEqual(['Whole run', 'true']);
      expect(pressed('Chart x-axis')[0]).toEqual(['Distance', 'true']);
      expect(text(el().querySelector('.view-note'))).toBe(
        'Intervals only needs two interval workouts.',
      );
    });

    const chart = () =>
      fixture.debugElement.query(By.directive(ChartComponent)).componentInstance as ChartComponent;
    const dataZoom = () => chart().options()['dataZoom'] as { start: number; end: number }[];

    it('R7 - zoom buttons pick 1x, 2x or 4x without a request', () => {
      loadComparison();
      expect(pressed('Chart zoom')).toEqual([
        ['1x', 'true'],
        ['2x', 'false'],
        ['4x', 'false'],
      ]);
      expect(dataZoom()[0].end).toBe(100);
      press('Chart zoom', 2);
      expect(buttons('Chart zoom')[2].getAttribute('aria-pressed')).toBe('true');
      expect(dataZoom()[0].end).toBe(25);
      http.expectNone(() => true);
    });

    it('035 R6 - a run and all its parts switch off together', () => {
      loadComparison();
      const headers = () =>
        ['.stats-card', '.table-card', 'app-zone-table'].map(
          (card) => el().querySelectorAll(`${card} thead th`).length,
        );
      expect(pressed('Runs shown')).toEqual([
        ['Earlier · 10 Nov', 'true'],
        ['Later · 24 Nov', 'true'],
      ]);
      expect(headers()).toEqual([3, 4, 3]);

      press('Runs shown', 0);
      expect(pressed('Runs shown')[0]).toEqual(['Earlier · 10 Nov', 'false']);
      expect(headers()).toEqual([2, 2, 2]); // the Difference column is gone too
      const areas = ['app-compare-graphs', '.stats-card', '.table-card', 'app-zone-table'];
      for (const area of areas) {
        expect(text(el().querySelector(area)), area).toContain('Later · 24 Nov');
        expect(text(el().querySelector(area)), area).not.toContain('Earlier · 10 Nov');
      }
      // The rep cards too: one run in the legend and in each card, and no difference or pill.
      press('Table shows', 4);
      const cards = el().querySelector('.table-card');
      expect(text(cards?.querySelector('.legend') ?? null)).toBe('Later · 24 Nov');
      expect(texts(cards, '.row-card:first-child thead th')).toEqual(['Metric', 'Later · 24 Nov']);
      expect(texts(cards, '.row-card:first-child tbody tr:first-child > *')).toEqual([
        'Pace',
        '4:04',
      ]);
      expect(cards?.querySelector('.pill')).toBeNull();

      press('Runs shown', 1);
      expect(text(el().querySelector('.prompt'))).toBe('Both runs are switched off.');
      expect(el().querySelector('table, app-compare-graphs')).toBeNull();
      http.expectNone(() => true);
    });

    it('035 R6 - the visible part stays when both runs were off, and resets with the x axis', () => {
      loadComparison();
      press('Chart zoom', 2);
      chart().zoomChange.emit({ start: 50, end: 75 });
      fixture.detectChanges();

      press('Runs shown', 0);
      press('Runs shown', 1);
      press('Runs shown', 0);
      expect(dataZoom()[0]).toMatchObject({ start: 50, end: 75 });

      for (const [group, index] of [
        ['Chart x-axis', 0],
        ['Chart view', 0],
        ['Chart zoom', 1],
      ] as const) {
        chart().zoomChange.emit({ start: 50, end: 75 });
        press(group, index);
        expect(dataZoom()[0].start, group).toBe(0);
      }
    });

    it('035 R6 - a new pair starts with both runs on', () => {
      loadComparison();
      press('Runs shown', 0);
      reselect(comparison());
      expect(pressed('Runs shown').map(([, on]) => on)).toEqual(['true', 'true']);
    });

    it('R7 - missing points notes', () => {
      const data = kmComparison();
      loadComparison(kmComparison({ runs: [{ ...data.runs[0], points: [] }, data.runs[1]] }));
      const card = () => el().querySelector('.chart-card');
      expect(texts(card(), '.note')).toEqual(['No per-km data for the Earlier · 10 Nov run.']);
      expect(el().querySelector('.chart-stub')).not.toBeNull();

      reselect(
        kmComparison({
          runs: [
            { ...data.runs[0], points: [] },
            { ...data.runs[1], points: [] },
          ],
          table: { ...data.table, average: null, rows: [] },
        }),
      );
      expect(text(card())).toBe('No pace data for these runs.');
      expect(el().querySelector('.chart-stub')).toBeNull();
      expect(el().querySelector('.stats-card')).not.toBeNull();
      expect(text(el().querySelector('.table-card'))).toBe(
        'KilometresNo per-km data for these runs.',
      );
    });

    it('R8 - stats table formats and drift footnote', () => {
      loadComparison();
      const card = el().querySelector('.stats-card');
      const headers = Array.from(card?.querySelectorAll('thead th') ?? []).map((th) => text(th));
      expect(headers).toEqual([
        'Stat',
        'Earlier · 10 Nov 5x6min threshold',
        'Later · 24 Nov 8x3min hills',
      ]);
      expect(card?.querySelectorAll('tbody tr').length).toBe(7);
      expect(texts(card, 'tbody tr:last-child > *')).toEqual(['HR drift', '—', '+3.8%']);
      expect(text(card)).toContain(DRIFT_FOOTNOTE);
    });

    it('035 R11 - table cells, differences and notes', () => {
      loadComparison();
      const card = () => el().querySelector('.table-card');
      expect(text(card()?.querySelector('h2') ?? null)).toBe('Reps');
      expect(pressed('Table shows')).toEqual([
        ['Pace', 'true'],
        ['Heart rate', 'false'],
        ['Power', 'false'],
        ['Cadence', 'false'],
        ['Show all reps', 'false'],
      ]);
      const firstRow = () => texts(card(), 'tbody tr:first-child > *');
      expect(firstRow()).toEqual(['All', '4:12', '4:04', '8 s/km faster']);
      press('Table shows', 1);
      expect(firstRow()).toEqual(['All', '166', '163', '−3 bpm']);

      // Show all: a card per row with every metric. Pressed again, it goes back to the picked metric.
      press('Table shows', 4);
      expect(pressed('Table shows').map(([, isPressed]) => isPressed)).toEqual([
        'false',
        'false',
        'false',
        'false',
        'true',
      ]);
      expect(texts(card(), '.row-card h3')).toEqual([
        'All reps 8 s/km faster',
        'Rep 1 2 s/km slower',
        'Rep 2',
      ]);
      // Pace, HR, Power and Cadence rows, each with both runs and the difference.
      expect(texts(card(), '.row-card:first-child tbody tr > *')).toEqual([
        ...['Pace', '4:12', '4:04', '−8 s'],
        ...['HR', '166', '163', '−3 bpm'],
        ...['Power', '285', '290', '+5 W'],
        ...['Cadence', '178', '178', '0 spm'],
      ]);
      press('Table shows', 4);
      expect(pressed('Table shows')[1]).toEqual(['Heart rate', 'true']);
      expect(card()?.querySelector('.row-card')).toBeNull();
      // Picking a metric also leaves the cards.
      press('Table shows', 4);
      press('Table shows', 2);
      expect(firstRow()).toEqual(['All', '285', '290', '+5 W']);
      // Rep 2 has no later side (and no power): an empty Difference cell, without a bar.
      expect(texts(card(), 'tbody tr:nth-child(3) > *')).toEqual(['2', '—', '—', '']);
      expect(card()?.querySelector('tbody tr:nth-child(3) .bar')).toBeNull();
      expect(text(card())).toContain('5x6min as 3-min pieces');
      expect(text(card())).toContain(PIECES_CAVEAT);

      // The picked metric stays for the next pair.
      reselect(
        comparison({ table: { ...PIECES, mode: 'reps', pieceMinutes: null, piecesRunId: null } }),
      );
      expect(pressed('Table shows')[2]).toEqual(['Power', 'true']);
      expect(texts(card(), '.note')).toEqual([]);

      reselect(kmComparison({ intervalsUnavailable: { reason: 'repsNotFound', runId: 1 } }));
      expect(text(card()?.querySelector('h2') ?? null)).toBe('Kilometres');
      expect(pressed('Table shows')[4]).toEqual(['Show all kilometres', 'false']);
      expect(texts(card(), '.note')).toEqual([
        "Showing kilometres: couldn't find the 5x6min reps in the Earlier · 10 Nov run.",
        'The last row can be shorter than 1 km.',
      ]);
    });
  });

  it('R1 - flip recreates compare page with new person', async () => {
    const fixture = await openInApp(WorkoutComparePage);
    http.expectOne((r) => r.url === RUNS).flush({ runs: COMPARE_RUNS });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    (el.querySelectorAll('.row input')[0] as HTMLInputElement).click();
    (el.querySelectorAll('.row input')[1] as HTMLInputElement).click();
    fixture.detectChanges();
    const pending = http.expectOne((r) => r.url === COMPARE);

    TestBed.inject(PersonStore).select('marina');
    fixture.detectChanges();

    expect(pending.cancelled).toBe(true);
    expect(el.querySelectorAll('.row').length).toBe(0);
    expect(el.querySelector('.run-list [role="status"]')).not.toBeNull();
    const request = http.expectOne((r) => r.url === RUNS);
    expect(request.request.params.get('type')).toBe('all');
    expect(request.request.headers.get('X-Person')).toBe('marina');
    request.flush({ runs: [] });
  });
});
