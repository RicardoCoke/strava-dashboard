import { Component } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { WeightResponse } from '../../core/api/weight.models';
import { personInterceptor } from '../../core/interceptors/person.interceptor';
import { PersonStore } from '../../core/person/person.store';
import { SyncStore } from '../../core/sync/sync.store';
import { stubCharts } from '../../testing/dashboard-fixtures';
import { SyncStoreStub } from '../../testing/sync-store-stub';
import { WEIGHT_BODY, weightDay, weightWeek } from '../../testing/weight-fixtures';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { WeightPage } from './weight-page';
import { WeightShell } from './weight-shell';

@Component({ selector: 'app-weekly-summary-bell', template: '' })
class BellStub {}

const WEIGHT = '/api/weight';
const RESYNC = '/api/withings/sync';

describe('WeightPage', () => {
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
    TestBed.overrideComponent(WeightPage, {
      remove: { imports: [WeeklySummaryBell] },
      add: { imports: [BellStub] },
    });
    TestBed.overrideComponent(WeightPage, {
      set: { providers: [{ provide: SyncStore, useValue: sync }] },
    });
    stubCharts();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    // A test here selects marina; don't leak that into spec files that run later in this worker.
    localStorage.clear();
  });

  describe('page', () => {
    let fixture: ComponentFixture<WeightPage>;

    beforeEach(() => {
      fixture = TestBed.createComponent(WeightPage);
      fixture.detectChanges();
    });

    const el = () => fixture.nativeElement as HTMLElement;
    const text = () => el().textContent?.replace(/\s+/g, ' ') ?? '';
    const buttons = () => Array.from(el().querySelectorAll<HTMLButtonElement>('.range button'));
    const rows = () => Array.from(el().querySelectorAll<HTMLLIElement>('ol.weeks li'));

    function respond(days: number, response: object = WEIGHT_BODY, status = 200): void {
      const request = http.expectOne((r) => r.url === WEIGHT);
      expect(request.request.params.get('days')).toBe(String(days));
      request.flush(response, { status, statusText: 'x' });
      fixture.detectChanges();
    }

    it('R6 - getWeight calls GET /api/weight with days', () => {
      const request = http.expectOne((r) => r.url === WEIGHT);
      expect(request.request.method).toBe('GET');
      expect(request.request.urlWithParams).toBe('/api/weight?days=90');
      request.flush(WEIGHT_BODY);
    });

    it('R7 - header has menu, title, switch and bell', () => {
      const header = el().querySelector('header.page-header');
      expect(header?.querySelector('.header-start')?.firstElementChild?.tagName).toBe(
        'APP-NAV-MENU',
      );
      expect(header?.querySelector('h1')?.textContent).toBe('Weight');
      expect(header?.querySelector('.header-actions app-person-switch')).not.toBeNull();
      expect(header?.querySelector('.header-actions app-weekly-summary-bell')).not.toBeNull();
      respond(90);
    });

    it('R8 - picker defaults to 90 days', () => {
      expect(el().querySelector('[role="group"]')?.getAttribute('aria-label')).toBe('Range');
      expect(buttons().map((b) => [b.textContent?.trim(), b.getAttribute('aria-pressed')])).toEqual(
        [
          ['1 week', 'false'],
          ['30 days', 'false'],
          ['60 days', 'false'],
          ['90 days', 'true'],
        ],
      );
      respond(90);
    });

    it('R8 - range change reloads and latest wins', () => {
      buttons()[0].click();
      fixture.detectChanges();
      buttons()[1].click();
      fixture.detectChanges();
      const requests = http.match((r) => r.url === WEIGHT);
      expect(requests.map((r) => r.request.params.get('days'))).toEqual(['90', '7', '30']);
      expect(requests.slice(0, 2).every((r) => r.cancelled)).toBe(true);
      requests[2].flush(WEIGHT_BODY);
      fixture.detectChanges();
      expect(buttons()[1].getAttribute('aria-pressed')).toBe('true');
      expect(el().querySelector('.chart-stub')?.getAttribute('aria-label')).toBe(
        'Weight per day with trend and 2-week projection, last 30 days',
      );
    });

    it('R8 - range is not stored', () => {
      const before = { ...localStorage };
      buttons()[0].click();
      fixture.detectChanges();
      http
        .match((r) => r.url === WEIGHT)
        .at(-1)
        ?.flush(WEIGHT_BODY);
      expect({ ...localStorage }).toEqual(before);
      expect(sessionStorage.length).toBe(0);
    });

    it('R9 - footnote and no-projection line', () => {
      respond(90);
      expect(text()).toContain('Dots: first weigh-in of each day');
      expect(el().querySelector('.no-projection')).toBeNull();
      sync.finish();
      fixture.detectChanges();
      const noBand = WEIGHT_BODY.days.map((day) => ({
        ...day,
        bandLowerKg: null,
        bandUpperKg: null,
      }));
      respond(90, { ...WEIGHT_BODY, days: noBand });
      expect(el().querySelector('.no-projection')?.textContent).toContain('No projection yet');
    });

    it('R10 - list in response order', () => {
      respond(90, {
        days: [weightDay()],
        weeks: [
          weightWeek(),
          weightWeek({
            weekStart: '2026-11-30',
            weekEnd: '2026-12-06',
            changeKg: 0.3,
            inProgress: false,
          }),
          weightWeek({
            weekStart: '2026-11-23',
            weekEnd: '2026-11-29',
            averageKg: null,
            changeKg: null,
            inProgress: false,
          }),
          weightWeek({
            weekStart: '2026-11-16',
            weekEnd: '2026-11-22',
            changeKg: null,
            inProgress: false,
          }),
        ],
        withings: null,
      } satisfies WeightResponse);
      expect(el().querySelector('ol')?.getAttribute('aria-label')).toBe('Weekly average');
      const [current, gain, empty, first] = rows();
      expect(current.textContent?.replace(/\s+/g, ' ').trim()).toBe(
        '7 Dec – 13 Dec in progress 82.4 kg -0.5',
      );
      expect(current.querySelector('.average')?.classList).toContain('tone-better');
      expect(current.querySelector('.change')?.classList).toContain('tone-better');
      expect(gain.querySelector('.change')?.classList).toContain('tone-worse');
      expect(gain.querySelector('.average')?.classList).toContain('tone-worse');
      expect(gain.textContent).not.toContain('in progress');
      expect(empty.textContent).toContain('no weigh-ins');
      expect(empty.querySelector('.change')).toBeNull();
      expect(empty.querySelector('[class*="tone-"]')).toBeNull();
      expect(first.querySelector('.change')).toBeNull();
      expect(first.querySelector('[class*="tone-"]')).toBeNull();
    });

    it('R11 - shows loading', () => {
      expect(el().querySelector('[role="status"]')?.textContent).toContain('Loading weight…');
      respond(90);
    });

    it('R11 - shows error with retry', () => {
      respond(90, { error: 'person_not_configured', message: 'x' }, 404);
      expect(text()).toContain("Couldn't load weight.");
      (el().querySelector('.retry') as HTMLButtonElement).click();
      fixture.detectChanges();
      respond(90, { unexpected: true });
      expect(text()).toContain("Couldn't load weight.");
    });

    it('R11 - empty range shows no weigh-ins text', () => {
      buttons()[2].click();
      fixture.detectChanges();
      const noWeights = WEIGHT_BODY.days.map((day) => ({ ...day, weightKg: null }));
      const latest = http.match((r) => r.url === WEIGHT).at(-1);
      expect(latest?.request.params.get('days')).toBe('60');
      latest?.flush({ ...WEIGHT_BODY, days: noWeights });
      fixture.detectChanges();
      expect(text()).toContain('No weigh-ins in the last 60 days.');
      expect(el().querySelector('.chart-stub')).toBeNull();
      expect(el().querySelector('ol')).toBeNull();
    });

    it('R11 - renders chart and weekly list', () => {
      respond(90);
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
      expect(rows().length).toBe(2);
      expect(sync.started).toBe(true);
    });

    const notice = () => el().querySelector<HTMLElement>('.withings');
    const connectLink = () => el().querySelector<HTMLAnchorElement>('.withings a');

    it('033 R9 - not connected shows Connect Withings link', () => {
      respond(90, { ...WEIGHT_BODY, withings: 'notConnected' });
      expect(notice()?.textContent).toContain('Weigh-ins from Garmin Connect.');
      expect(notice()?.getAttribute('role')).toBeNull();
      expect(connectLink()?.textContent?.trim()).toBe('Connect Withings');
      expect(connectLink()?.getAttribute('href')).toBe('/api/withings/connect');
      expect(connectLink()?.hasAttribute('target')).toBe(false);
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
    });

    it('033 R9 - not connected shows the link in the empty state too', () => {
      const noWeights = WEIGHT_BODY.days.map((day) => ({ ...day, weightKg: null }));
      respond(90, { ...WEIGHT_BODY, days: noWeights, withings: 'notConnected' });
      expect(connectLink()?.getAttribute('href')).toBe('/api/withings/connect');
      expect(text()).toContain('No weigh-ins in the last 90 days.');
    });

    it('033 R9 - disconnected shows alert with link and keeps chart', () => {
      respond(90, { ...WEIGHT_BODY, withings: 'disconnected' });
      expect(notice()?.getAttribute('role')).toBe('alert');
      expect(notice()?.textContent).toContain('Withings disconnected. Showing saved weigh-ins.');
      expect(connectLink()?.getAttribute('href')).toBe('/api/withings/connect');
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
      expect(rows().length).toBe(2);
    });

    it('033 R9 - connected or null shows no notice', () => {
      respond(90, { ...WEIGHT_BODY, withings: 'connected' });
      expect(notice()).toBeNull();
      expect(el().querySelector('a[href="/api/withings/connect"]')).toBeNull();
      // null, and no `withings` key at all (an older backend).
      for (const body of [WEIGHT_BODY, { days: WEIGHT_BODY.days, weeks: WEIGHT_BODY.weeks }]) {
        buttons()[2].click();
        fixture.detectChanges();
        respond(60, body);
        expect(notice()).toBeNull();
      }
    });

    it('033 R9 - no notice while loading or on error', () => {
      expect(notice()).toBeNull();
      respond(90, { error: 'internal_error' }, 500);
      expect(text()).toContain("Couldn't load weight.");
      expect(notice()).toBeNull();
    });

    it('033 R9 - quiet reload updates the notice', () => {
      respond(90, { ...WEIGHT_BODY, withings: 'connected' });
      sync.finish();
      fixture.detectChanges();
      respond(90, { ...WEIGHT_BODY, withings: 'disconnected' });
      expect(el().querySelector('.loading')).toBeNull();
      expect(notice()?.getAttribute('role')).toBe('alert');
    });

    const connected: WeightResponse = { ...WEIGHT_BODY, withings: 'connected' };
    const resyncButton = () => el().querySelector<HTMLButtonElement>('.resync button');
    const label = () => resyncButton()?.textContent?.trim();
    const syncError = () => el().querySelector('.resync [role="alert"]');

    function press(): void {
      resyncButton()?.click();
      fixture.detectChanges();
    }

    function answerSync(status: number): void {
      http.expectOne(RESYNC).flush(null, { status, statusText: 'x' });
      fixture.detectChanges();
    }

    it('034 R4 - connected shows the button, also when empty', () => {
      respond(90, connected);
      expect(label()).toBe('Re-sync Withings');
      expect(resyncButton()?.disabled).toBe(false);
      buttons()[2].click();
      fixture.detectChanges();
      const noWeights = WEIGHT_BODY.days.map((day) => ({ ...day, weightKg: null }));
      respond(60, { ...connected, days: noWeights });
      expect(text()).toContain('No weigh-ins in the last 60 days.');
      expect(label()).toBe('Re-sync Withings');
    });

    it('034 R4 - no button unless loaded and connected', () => {
      expect(resyncButton()).toBeNull();
      respond(90, { error: 'internal_error' }, 500);
      expect(resyncButton()).toBeNull();
      const { days, weeks } = WEIGHT_BODY;
      for (const body of [
        { days, weeks },
        { days, weeks, withings: null },
        { days, weeks, withings: 'notConnected' },
        { days, weeks, withings: 'disconnected' },
      ]) {
        buttons()[2].click();
        fixture.detectChanges();
        respond(60, body);
        expect(resyncButton()).toBeNull();
      }
    });

    it('034 R5 - syncs once, then reloads in place', () => {
      respond(90, connected);
      press();
      expect(label()).toBe('Syncing…');
      expect(resyncButton()?.disabled).toBe(true);
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
      press();
      const post = http.expectOne(RESYNC);
      expect(post.request.method).toBe('POST');
      post.flush(null, { status: 204, statusText: 'x' });
      fixture.detectChanges();
      expect(label()).toBe('Re-sync Withings');
      expect(resyncButton()?.disabled).toBe(false);
      expect(el().querySelector('.loading')).toBeNull();
      respond(90, { ...connected, weeks: [weightWeek({ averageKg: 81.9 })] });
      expect(rows().length).toBe(1);
      expect(rows()[0].textContent).toContain('81.9 kg');
      expect(syncError()).toBeNull();
    });

    it('034 R5 - range change while syncing', () => {
      respond(90, connected);
      press();
      buttons()[1].click();
      fixture.detectChanges();
      respond(30, connected);
      expect(label()).toBe('Syncing…');
      expect(resyncButton()?.disabled).toBe(true);
      answerSync(204);
      respond(30, connected);
      expect(resyncButton()?.disabled).toBe(false);
    });

    it('034 R6 - failure keeps the content and clears on retry or range change', () => {
      respond(90, connected);
      press();
      answerSync(503);
      expect(syncError()?.textContent).toBe("Couldn't sync with Withings.");
      expect(resyncButton()?.disabled).toBe(false);
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
      expect(rows().length).toBe(2);
      http.expectNone((r) => r.url === WEIGHT);

      press();
      expect(syncError()).toBeNull();
      http.expectOne(RESYNC).error(new ProgressEvent('error'));
      fixture.detectChanges();
      expect(syncError()).not.toBeNull();

      buttons()[1].click();
      fixture.detectChanges();
      respond(30, connected);
      expect(syncError()).toBeNull();
    });

    it('034 R6 - 409 shows the disconnected notice, not the error', () => {
      respond(90, connected);
      press();
      answerSync(409);
      expect(syncError()).toBeNull();
      respond(90, { ...WEIGHT_BODY, withings: 'disconnected' });
      expect(notice()?.textContent).toContain('Withings disconnected. Showing saved weigh-ins.');
      expect(resyncButton()).toBeNull();
      expect(text()).not.toContain("Couldn't sync with Withings.");
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
    });

    it('R11 - reloads quietly when dataVersion changes', () => {
      respond(90);
      sync.finish();
      fixture.detectChanges();
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
      respond(90, {}, 500);
      expect(el().querySelectorAll('.chart-stub').length).toBe(1);
    });
  });

  it('R7 - flip recreates weight page with new person', () => {
    const fixture = TestBed.createComponent(WeightShell);
    fixture.detectChanges();
    http.expectOne((r) => r.url === WEIGHT).flush(WEIGHT_BODY);
    fixture.detectChanges();
    (fixture.nativeElement.querySelectorAll('.range button')[0] as HTMLButtonElement).click();
    fixture.detectChanges();
    const pending = http.expectOne((r) => r.params.get('days') === '7');

    TestBed.inject(PersonStore).select('marina');
    fixture.detectChanges();

    expect(pending.cancelled).toBe(true);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('.chart-stub').length).toBe(0);
    expect(el.querySelector('[role="status"]')).not.toBeNull();
    const request = http.expectOne((r) => r.url === WEIGHT);
    expect(request.request.params.get('days')).toBe('90');
    expect(request.request.headers.get('X-Person')).toBe('marina');
    request.flush(WEIGHT_BODY);
  });
});
