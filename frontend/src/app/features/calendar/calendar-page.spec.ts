import { Component } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  TestRequest,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RunWeatherDay } from '../../core/api/run-weather.models';
import { personInterceptor } from '../../core/interceptors/person.interceptor';
import { PersonStore } from '../../core/person/person.store';
import { SyncStore } from '../../core/sync/sync.store';
import {
  NEXT_MONDAY,
  TODAY,
  addDays,
  calendarResponse,
  calendarRun,
  weatherDay,
} from '../../testing/calendar-fixtures';
import { formatShortDate } from '../../shared/format/dates';
import { SyncStoreStub } from '../../testing/sync-store-stub';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { CalendarPage } from './calendar-page';
import { CalendarShell } from './calendar-shell';

@Component({ selector: 'app-weekly-summary-bell', template: '' })
class BellStub {}

const CALENDAR = '/api/calendar';
const WEATHER = '/api/run-weather';

describe('CalendarPage', () => {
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
    TestBed.overrideComponent(CalendarPage, {
      remove: { imports: [WeeklySummaryBell] },
      add: { imports: [BellStub] },
    });
    TestBed.overrideComponent(CalendarPage, {
      set: { providers: [{ provide: SyncStore, useValue: sync }] },
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // R11: nothing else, such as /api/training-plan, was requested.
    http.verify();
    localStorage.clear();
  });

  describe('page', () => {
    let fixture: ComponentFixture<CalendarPage>;

    beforeEach(() => {
      fixture = TestBed.createComponent(CalendarPage);
      fixture.detectChanges();
    });

    const el = () => fixture.nativeElement as HTMLElement;
    const all = (selector: string) => Array.from(el().querySelectorAll<HTMLElement>(selector));
    const text = (node: Element | null) => node?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
    const weeks = () => all('section.week');
    const day = (date: string) =>
      all('.day').find((tile) => text(tile.querySelector('.day-date')) === formatShortDate(date)) ??
      null;
    const button = () => el().querySelector<HTMLButtonElement>('.load-older');

    function calendar(weeksParam: number): TestRequest {
      const request = http.expectOne((r) => r.url === CALENDAR);
      expect(request.request.params.get('weeks')).toBe(String(weeksParam));
      return request;
    }

    function respond(weeksParam = 12, body: object = calendarResponse(weeksParam)): void {
      calendar(weeksParam).flush(body);
      fixture.detectChanges();
    }

    function weather(days: RunWeatherDay[] = []): void {
      http.expectOne(WEATHER).flush({ days });
      fixture.detectChanges();
    }

    function fail(weeksParam: number): void {
      calendar(weeksParam).flush('x', { status: 500, statusText: 'x' });
      fixture.detectChanges();
    }

    it('R1 - header has menu, title, switch and bell', () => {
      weather();
      respond();
      expect(el().querySelector('header.page-header .header-start app-nav-menu')).not.toBeNull();
      expect(text(el().querySelector('.header-start h1'))).toBe('Calendar');
      expect(el().querySelector('.header-actions app-person-switch')).not.toBeNull();
      expect(el().querySelector('.header-actions app-weekly-summary-bell')).not.toBeNull();
    });

    it('R2 - getCalendar calls GET /api/calendar with weeks', () => {
      weather();
      const request = calendar(12);
      expect(request.request.method).toBe('GET');
      expect(request.request.urlWithParams).toBe('/api/calendar?weeks=12');
      request.flush(calendarResponse());
    });

    it('R14 - shows loading', () => {
      const status = el().querySelector('[role="status"]');
      expect(status?.querySelector('app-ring-spinner')).not.toBeNull();
      expect(text(status)).toBe('Loading calendar…');
      expect(el().querySelector('app-person-switch')).not.toBeNull();
      weather();
      respond();
    });

    it('R3 - loads 12 weeks and shows load older button', () => {
      weather();
      respond();
      expect(weeks().length).toBe(13);
      expect(text(weeks()[0].querySelector('.week-label'))).toBe('14 Dec – 20 Dec');
      expect(text(weeks()[1].querySelector('.week-label'))).toBe('7 Dec – 13 Dec');
      expect(text(button())).toBe('Load older weeks');
      expect(button()?.type).toBe('button');
    });

    it('R3 - no load older button when there are no older weeks', () => {
      weather();
      respond(12, calendarResponse(12, { hasOlder: false }));
      expect(button()).toBeNull();
    });

    it('R3 - load older weeks requests 24 and keeps rows while pending', () => {
      weather();
      respond();
      button()?.click();
      fixture.detectChanges();
      const pending = calendar(24);
      expect(weeks().length).toBe(13);
      expect(button()?.disabled).toBe(true);
      expect(text(button())).toBe('Loading…');

      pending.flush(calendarResponse(24));
      fixture.detectChanges();
      expect(weeks().length).toBe(25);
      expect(button()?.disabled).toBe(false);
      button()?.click();
      calendar(36).flush(calendarResponse(36, { hasOlder: false }));
    });

    it('R3 - a sync while older weeks load keeps the 24-week request', () => {
      weather();
      respond();
      button()?.click();
      calendar(24);
      sync.finish();
      fixture.detectChanges();
      calendar(24).flush(calendarResponse(24));
      fixture.detectChanges();
      expect(weeks().length).toBe(25);
      expect(button()?.disabled).toBe(false);
    });

    it('R14 - load older failure keeps rows and offers retry', () => {
      weather();
      respond();
      button()?.click();
      fail(24);
      expect(weeks().length).toBe(13);
      expect(text(el().querySelector('.more-error[role="alert"]'))).toBe(
        "Couldn't load older weeks.",
      );
      expect(button()?.disabled).toBe(false);
      button()?.click();
      fixture.detectChanges();
      expect(el().querySelector('.more-error')).toBeNull();
      calendar(24).flush(calendarResponse(24));
    });

    it('R3 - week count is not stored', () => {
      weather();
      respond();
      button()?.click();
      calendar(24).flush(calendarResponse(24));
      expect(localStorage.length).toBe(0);
      expect(sessionStorage.length).toBe(0);
    });

    it('R4 - day headers show dates and today is highlighted', () => {
      weather();
      respond();
      expect(all('section.week')[1].querySelectorAll('.day-date')[1].textContent).toBe('Tue 8 Dec');
      const today = all('.day.today');
      expect(today.length).toBe(1);
      expect(today[0]).toBe(day(TODAY) as HTMLElement);
      expect(today[0].getAttribute('aria-current')).toBe('date');
      expect(text(today[0].querySelector('.badge'))).toBe('Today');
      expect(all('[aria-current="date"]').length).toBe(1);
      expect(all('.badge').length).toBe(1);
    });

    it('R4 - day without runs renders an empty tile', () => {
      weather();
      respond();
      const empty = day('2026-11-03');
      expect(empty).not.toBeNull();
      expect(empty?.querySelector('.run-card')).toBeNull();
      expect(text(empty)).toBe('Tue 3 Nov');
    });

    it('R6 - two runs give two cards', () => {
      weather();
      const runs = {
        '2026-12-08': [
          calendarRun({ id: 1, name: 'Early', gapSecondsPerKm: 299 }),
          calendarRun({ id: 2, name: 'Late' }),
        ],
      };
      respond(12, calendarResponse(12, { runs }));
      const cards = Array.from(day('2026-12-08')?.querySelectorAll('.run-card') ?? []);
      expect(cards.map((card) => text(card.querySelector('.run-name')))).toEqual(['Early', 'Late']);
      expect(Array.from(cards[0].children).map((child) => child.className)).toEqual([
        'run-head',
        'run-hr',
        'run-pace',
        'run-gap',
        'run-load',
        'zone-bar',
        'run-name',
      ]);
      expect(Array.from(cards[0].querySelectorAll('span:not(.zone)')).map(text)).toEqual([
        '50:10',
        '10.0 km',
        '152 bpm',
        '5:01 /km',
        'GAP 4:59 /km',
        'Load 72.2',
        'Early',
      ]);
      const zones = Array.from(cards[0].querySelectorAll<HTMLElement>('.zone-bar .zone'));
      expect(zones.map((zone) => [zone.dataset['zone'], zone.style.flexGrow])).toEqual([
        ['easy', '1800'],
        ['subt', '1100'],
        ['hard', '110'],
      ]);
      expect(cards[0].querySelector('.zone-bar')?.getAttribute('role')).toBe('img');
      expect(cards[1].querySelector('.run-gap')).toBeNull();
    });

    it('R6 - run name is plain text with Run fallback', () => {
      weather();
      const runs = {
        '2026-12-08': [calendarRun({ id: 1, name: '<b>x</b>' }), calendarRun({ id: 2, name: '' })],
      };
      respond(12, calendarResponse(12, { runs }));
      const names = Array.from(day('2026-12-08')?.querySelectorAll('.run-name') ?? []);
      expect(names.map((name) => name.textContent)).toEqual(['<b>x</b>', 'Run']);
      expect(names[0].querySelector('b')).toBeNull();
    });

    it('R6 - cards are not interactive', () => {
      weather();
      respond();
      const card = el().querySelector('.run-card');
      expect(card).not.toBeNull();
      expect(card?.querySelector('a, button, [tabindex]')).toBeNull();
      expect(card?.hasAttribute('tabindex')).toBe(false);
    });

    it('R9 - next week has no totals', () => {
      weather();
      respond();
      const [next, current, past] = weeks().map((week) => week.querySelector('.week-summary'));
      expect(next?.querySelector('dl')).toBeNull();
      expect(text(next?.querySelector('.tag') ?? null)).toBe('Next week');
      expect(text(current?.querySelector('.tag') ?? null)).toBe('This week');
      expect(past?.querySelector('.tag')).toBeNull();
      expect(weeks()[1].getAttribute('aria-label')).toBe('Week 7 Dec – 13 Dec');
      const terms = Array.from(current?.querySelectorAll('dt') ?? []).map(text);
      expect(terms).toEqual([
        'Time',
        'Distance',
        'Load',
        'Elevation',
        'Fitness',
        'Fatigue',
        'Form',
        'Ramp',
        'Zone mix',
      ]);
      const ramp = current?.querySelectorAll('dd')[7];
      expect(text(ramp ?? null)).toBe('+12%');
      expect(ramp?.classList).toContain('warning');
    });

    it('R12 - summary precedes Monday to Sunday in the DOM', () => {
      weather();
      respond();
      const children = Array.from(weeks()[1].children);
      expect(children.map((child) => child.className.split(' ')[0])).toEqual([
        'week-summary',
        ...Array(7).fill('day'),
      ]);
      expect(text(children[1].querySelector('.day-date'))).toBe('Mon 7 Dec');
      expect(text(children[7].querySelector('.day-date'))).toBe('Sun 13 Dec');
    });

    it('R15 - a week collapses to its summary and expands again, also after a sync', () => {
      weather();
      respond();
      const toggle = () => weeks()[1].querySelector<HTMLButtonElement>('.week-toggle');
      const days = (index: number) => weeks()[index].querySelectorAll('.day').length;
      expect(toggle()?.type).toBe('button');
      expect(toggle()?.getAttribute('aria-expanded')).toBe('true');

      toggle()?.click();
      fixture.detectChanges();
      expect(toggle()?.getAttribute('aria-expanded')).toBe('false');
      expect(days(1)).toBe(0);
      expect(weeks()[1].querySelector('.week-summary dl')).not.toBeNull();
      expect(days(0)).toBe(7);

      sync.finish();
      fixture.detectChanges();
      calendar(12).flush(calendarResponse(12));
      fixture.detectChanges();
      expect(days(1)).toBe(0);

      toggle()?.click();
      fixture.detectChanges();
      expect(toggle()?.getAttribute('aria-expanded')).toBe('true');
      expect(days(1)).toBe(7);
    });

    it('R11 - every next-week day with a forecast shows weather, past days never', () => {
      // The forecast starts today, as Open-Meteo's does.
      weather(Array.from({ length: 16 }, (_, i) => weatherDay(addDays(TODAY, i))));
      respond();
      const nextWeek = Array.from({ length: 7 }, (_, i) => addDays(NEXT_MONDAY, i));
      expect(nextWeek.every((date) => day(date)?.querySelector('.weather') !== null)).toBe(true);
      expect(day(TODAY)?.querySelector('.weather')).not.toBeNull();
      expect(day('2026-12-08')?.querySelector('.weather')).toBeNull();
      expect(day(NEXT_MONDAY)?.querySelector('.run-card, .session')).toBeNull();
    });

    it('R11 - weather cell icon, rain, temperature and wind arrow', () => {
      weather([weatherDay(NEXT_MONDAY)]);
      respond();
      const cell = day(NEXT_MONDAY)?.querySelector<HTMLElement>('.weather');
      expect(cell?.dataset['condition']).toBe('rain');
      expect(
        cell?.querySelector('app-weather-icon svg[role="img"]')?.getAttribute('aria-label'),
      ).toBe('Forecast 09:00-11:00: rain');
      expect(text(cell?.querySelector('.rain-mm') ?? null)).toBe('1.2 mm');
      expect(text(cell?.querySelector('.temp') ?? null)).toBe('4–11°C');
      const wind = cell?.querySelector('.wind');
      expect(text(wind ?? null)).toBe('18 km/h');
      expect(wind?.getAttribute('aria-label')).toBe('Wind up to 18 km/h from NW');
      const arrow = wind?.querySelector<SVGElement>('svg');
      expect(arrow?.getAttribute('aria-hidden')).toBe('true');
      expect(arrow?.style.transform).toBe('rotate(132deg)');
    });

    it('R11 - weather failure leaves the calendar without weather or error', () => {
      respond();
      expect(el().querySelector('.weather')).toBeNull();
      http.expectOne(WEATHER).flush('x', { status: 503, statusText: 'x' });
      fixture.detectChanges();
      expect(weeks().length).toBe(13);
      expect(el().querySelector('.weather, .weather-credit, [role="alert"]')).toBeNull();
    });

    it('R11 - weather arriving after the calendar keeps the loaded weeks', () => {
      respond();
      button()?.click();
      calendar(24).flush(calendarResponse(24));
      fixture.detectChanges();
      weather([weatherDay(NEXT_MONDAY)]);
      expect(weeks().length).toBe(25);
      expect(day(NEXT_MONDAY)?.querySelector('.weather')).not.toBeNull();
    });

    it('R11 - Open-Meteo credit shown only with weather', () => {
      weather([weatherDay(NEXT_MONDAY)]);
      respond();
      const credit = el().querySelector('.weather-credit');
      expect(text(credit)).toBe('Weather data by Open-Meteo.com (CC BY 4.0)');
      const links = Array.from(credit?.querySelectorAll('a') ?? []);
      expect(links.map((link) => link.getAttribute('href'))).toEqual([
        'https://open-meteo.com/',
        'https://creativecommons.org/licenses/by/4.0/',
      ]);
      expect(links.every((link) => link.rel === 'noopener noreferrer')).toBe(true);
      expect(links.every((link) => link.target === '_blank')).toBe(true);
    });

    it('R11 - no training plan request and no sessions', () => {
      weather();
      respond();
      http.expectNone('/api/training-plan');
      expect(el().querySelector('.session')).toBeNull();
    });

    it('R14 - shows error with retry', () => {
      weather();
      fail(12);
      const alert = el().querySelector('[role="alert"]');
      expect(text(alert?.querySelector('p') ?? null)).toBe("Couldn't load the calendar.");
      (alert?.querySelector('.retry') as HTMLButtonElement).click();
      fixture.detectChanges();
      expect(el().querySelector('[role="status"]')).not.toBeNull();
      calendar(12).flush({ unexpected: true });
      fixture.detectChanges();
      expect(el().querySelector('[role="alert"]')).not.toBeNull();
    });

    it('R14 - empty notice with the grid still shown', () => {
      weather([weatherDay(NEXT_MONDAY)]);
      respond(12, calendarResponse(12, { runs: {} }));
      expect(text(el().querySelector('.empty'))).toBe('No runs in these weeks.');
      expect(weeks().length).toBe(13);
      expect(all('.day').length).toBe(13 * 7);
      expect(day(NEXT_MONDAY)?.querySelector('.weather')).not.toBeNull();
      expect(button()).not.toBeNull();
    });

    it('R14 - renders weeks', () => {
      weather();
      respond();
      expect(el().querySelector('.empty')).toBeNull();
      expect(all('.run-card').length).toBe(1);
      expect(sync.started).toBe(true);
    });

    it('R14 - reloads quietly with the loaded week count after a sync', () => {
      weather();
      respond();
      button()?.click();
      calendar(24).flush(calendarResponse(24));
      fixture.detectChanges();

      sync.finish();
      fixture.detectChanges();
      const quiet = calendar(24);
      expect(el().querySelector('[role="status"]')).toBeNull();
      expect(weeks().length).toBe(25);
      quiet.flush('x', { status: 500, statusText: 'x' });
      fixture.detectChanges();
      expect(weeks().length).toBe(25);
      expect(el().querySelector('[role="alert"]')).toBeNull();
    });
  });

  it('R13 - flip recreates the calendar for the new person', () => {
    const fixture = TestBed.createComponent(CalendarShell);
    fixture.detectChanges();
    http.expectOne(WEATHER).flush({ days: [] });
    http.expectOne((r) => r.url === CALENDAR).flush(calendarResponse());
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.load-older') as HTMLButtonElement).click();
    fixture.detectChanges();
    const pending = http.expectOne((r) => r.params.get('weeks') === '24');

    TestBed.inject(PersonStore).select('marina');
    fixture.detectChanges();

    expect(pending.cancelled).toBe(true);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('section.week').length).toBe(0);
    expect(el.querySelector('[role="status"]')).not.toBeNull();
    const weather = http.expectOne(WEATHER);
    expect(weather.request.headers.get('X-Person')).toBe('marina');
    weather.flush({ days: [] });
    const request = http.expectOne((r) => r.url === CALENDAR);
    expect(request.request.params.get('weeks')).toBe('12');
    expect(request.request.headers.get('X-Person')).toBe('marina');
    request.flush(calendarResponse());
  });
});
