import { Component } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { GymResponse } from '../../core/api/gym.models';
import { personInterceptor } from '../../core/interceptors/person.interceptor';
import { PersonStore } from '../../core/person/person.store';
import {
  GYM_BODY,
  GYM_WORKOUT_A,
  GYM_WORKOUT_B,
  gymBlock,
  gymExercise,
} from '../../testing/gym-fixtures';
import { openInApp } from '../../testing/open-in-app';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { GymPage } from './gym-page';

@Component({ selector: 'app-weekly-summary-bell', template: '' })
class BellStub {}

const GYM = '/api/gym';

describe('GymPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([personInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    TestBed.overrideComponent(GymPage, {
      remove: { imports: [WeeklySummaryBell] },
      add: { imports: [BellStub] },
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  describe('page', () => {
    let fixture: ComponentFixture<GymPage>;

    beforeEach(() => {
      fixture = TestBed.createComponent(GymPage);
      fixture.detectChanges();
    });

    const el = () => fixture.nativeElement as HTMLElement;
    const text = (node: Element | null = el()) =>
      node?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
    const picker = () =>
      Array.from(el().querySelectorAll<HTMLButtonElement>('[aria-label="Workout"] button'));
    const tbodies = () => Array.from(el().querySelectorAll('table.sheet tbody'));

    function respond(body: object = GYM_BODY, status = 200): void {
      http.expectOne(GYM).flush(body, { status, statusText: 'x' });
      fixture.detectChanges();
    }

    it('R8 - header has menu, title, switch and bell', () => {
      const header = el().querySelector('header.page-header');
      expect(header?.querySelector('.header-start app-nav-menu')).not.toBeNull();
      expect(text(header?.querySelector('.header-start h1') ?? null)).toBe('Gym');
      expect(header?.querySelector('.header-actions app-person-switch')).not.toBeNull();
      expect(header?.querySelector('.header-actions app-weekly-summary-bell')).not.toBeNull();
      respond();
    });

    it('R12 - shows loading', () => {
      const status = el().querySelector('[role="status"]');
      expect(status?.querySelector('app-ring-spinner')).not.toBeNull();
      expect(text(status)).toBe('Loading workouts…');
      respond();
      expect(el().querySelector('[role="status"]')).toBeNull();
    });

    it('R12 - only GET /api/gym is requested', () => {
      const request = http.expectOne(GYM);
      expect(request.request.method).toBe('GET');
      request.flush(GYM_BODY);
    });

    it('R12 - empty list shows no workouts', () => {
      respond({ workouts: [] });
      expect(text(el().querySelector('.card.status-card'))).toBe('No gym workouts yet.');
      expect(picker().length).toBe(0);
      expect(el().querySelector('.workout-title')).toBeNull();
      expect(el().querySelector('.sets-bar')).toBeNull();
      expect(el().querySelector('table')).toBeNull();
    });

    it('R12 - error texts for 503, 422 and others with retry', () => {
      const alert = () => el().querySelector('[role="alert"]');
      const retry = () => (alert()?.querySelector('button.retry') as HTMLButtonElement).click();

      respond({ error: 'gym_unavailable', message: 'x' }, 503);
      expect(text(alert()?.querySelector('p') ?? null)).toBe(
        "Couldn't read the gym workout files.",
      );
      retry();
      fixture.detectChanges();
      respond({ error: 'gym_invalid', message: 'b.csv: row 3 has no Block' }, 422);
      expect(text(alert()?.querySelector('p') ?? null)).toBe(
        'A workout file has a problem: b.csv: row 3 has no Block',
      );
      retry();
      fixture.detectChanges();
      respond({ error: 'person_not_configured', message: 'x' }, 404);
      expect(text(alert()?.querySelector('p') ?? null)).toBe("Couldn't load the gym workouts.");
      retry();
      fixture.detectChanges();
      respond({ workouts: 'nope' });
      expect(text(alert()?.querySelector('p') ?? null)).toBe("Couldn't load the gym workouts.");
      retry();
      fixture.detectChanges();
      respond();
      expect(alert()).toBeNull();
    });

    it('R12 - renders picker, title, card and sheet', () => {
      respond();
      const order = Array.from(
        el().querySelectorAll(
          '[aria-label="Workout"], .workout-title, .subtitle, .muscles, .sheet',
        ),
      ).map((node) => node.className || node.getAttribute('aria-label'));
      expect(order).toEqual(['range', 'workout-title', 'subtitle', 'card muscles', 'sheet']);
    });

    it('R9 - picker only with two or more workouts', () => {
      respond();
      expect(picker().map((button) => text(button))).toEqual(['Workout A', 'Workout B']);
      expect(picker().map((button) => button.getAttribute('aria-pressed'))).toEqual([
        'true',
        'false',
      ]);
      expect(picker().every((button) => button.type === 'button')).toBe(true);
    });

    it('R9 - one workout has no picker', () => {
      respond({ workouts: [GYM_WORKOUT_A] } satisfies GymResponse);
      expect(el().querySelector('[aria-label="Workout"]')).toBeNull();
      expect(text(el().querySelector('.workout-title'))).toBe('Workout A');
    });

    it('R9 - picking Workout B shows it without a request', () => {
      respond();
      picker()[1].click();
      fixture.detectChanges();
      http.expectNone(GYM);
      expect(picker().map((button) => button.getAttribute('aria-pressed'))).toEqual([
        'false',
        'true',
      ]);
      expect(text(el().querySelector('.workout-title'))).toBe('Workout B');
      expect(text(el().querySelector('.total'))).toBe('Total 1 set');
      expect(tbodies().length).toBe(1);
      expect(localStorage.length).toBe(0);
      expect(sessionStorage.length).toBe(0);
    });

    it('R9 - title and optional subtitle', () => {
      respond();
      expect(el().querySelector('h2.workout-title')?.textContent?.trim()).toBe('Workout A');
      expect(text(el().querySelector('p.subtitle'))).toBe('Heavy · ~40 min');
      picker()[1].click();
      fixture.detectChanges();
      expect(el().querySelector('.subtitle')).toBeNull();
    });

    it('R10 - bar segments, legend and total', () => {
      respond();
      expect(text(el().querySelector('.muscles h2'))).toBe('Sets per muscle');
      expect(text(el().querySelector('.total'))).toBe('Total 13 sets');
      const bar = el().querySelector('.sets-bar');
      expect(bar?.getAttribute('aria-hidden')).toBe('true');
      const segments = Array.from(bar?.children ?? []) as HTMLElement[];
      expect(segments.map((s) => [s.dataset['group'], s.style.flexGrow])).toEqual([
        ['legs', '6'],
        ['calf', '4'],
        ['plyo', '3'],
      ]);
      const items = Array.from(el().querySelectorAll('ul.legend li'));
      expect(items.map((item) => text(item))).toEqual(['Legs 6', 'Calf 4', 'Plyo 3']);
      expect(items.map((item) => item.querySelector('.dot')?.getAttribute('aria-hidden'))).toEqual([
        'true',
        'true',
        'true',
      ]);
    });

    it('R10 - footnote text', () => {
      respond();
      expect(text(el().querySelector('.muscles .note'))).toBe(
        'Warm-up not counted · a per-leg set counts once',
      );
    });

    it('R10 - no working sets hides bar and legend', () => {
      respond({
        workouts: [{ ...GYM_WORKOUT_B, muscles: [], totalSets: 0 }],
      } satisfies GymResponse);
      expect(el().querySelector('.sets-bar')).toBeNull();
      expect(el().querySelector('.legend')).toBeNull();
      expect(text(el().querySelector('.total'))).toBe('Total 0 sets');
      expect(el().querySelector('.muscles .note')).not.toBeNull();
    });

    it('R11 - one tbody per block with summary', () => {
      respond();
      const headings = Array.from(el().querySelectorAll('table.sheet thead th')).map((th) =>
        text(th),
      );
      expect(headings).toEqual(['Exercise', 'Sets × reps', 'Rest']);
      expect(tbodies().length).toBe(4);
      const blocks = tbodies().map((body) => body.querySelector('tr:first-child th'));
      expect(blocks.map((th) => [th?.getAttribute('colspan'), th?.getAttribute('scope')])).toEqual(
        Array(4).fill(['3', 'rowgroup']),
      );
      expect(blocks.map((th) => text(th))).toEqual([
        'Warm-up not counted',
        'Plyos Plyo · 3 sets',
        'Strength Legs · 6 sets',
        'At home Calf · 4 sets',
      ]);
      expect(el().querySelectorAll('table.sheet tbody tr:not(:first-child)').length).toBe(5);
    });

    it('R11 - row shows dot, cue, load and rest', () => {
      respond();
      const row = tbodies()[1].querySelectorAll('tr')[1];
      const cells = Array.from(row.querySelectorAll('td'));
      expect(cells[0].querySelector('.dot')?.getAttribute('data-group')).toBe('plyo');
      expect(cells[0].querySelector('.dot')?.getAttribute('aria-hidden')).toBe('true');
      expect(text(cells[0].querySelector('.visually-hidden'))).toBe('Plyo:');
      expect(text(cells[0])).toBe('Plyo: Single-leg hop Quiet landings');
      expect(text(cells[0].querySelector('.cue'))).toBe('Quiet landings');
      expect(text(cells[1])).toBe('3 × 6/leg Bodyweight');
      expect(text(cells[1].querySelector('.load'))).toBe('Bodyweight');
      expect(text(cells[2])).toBe('45 s');

      const warmUp = tbodies()[0].querySelectorAll('tr')[1];
      expect(warmUp.querySelector('.dot')?.getAttribute('data-group')).toBe('warmup');
      expect(warmUp.querySelector('.cue')).toBeNull();
      expect(warmUp.querySelector('.load')).toBeNull();
      expect(text(warmUp.querySelectorAll('td')[2])).toBe('');
    });

    it('R11 - file text is not rendered as HTML', () => {
      const exercise = gymExercise({ name: '<b>x</b>', cue: '<i>y</i>' });
      respond({ workouts: [{ ...GYM_WORKOUT_B, blocks: [gymBlock({ exercises: [exercise] })] }] });
      expect(el().querySelector('table b, table i')).toBeNull();
      expect(el().querySelector('table')?.textContent).toContain('<b>x</b>');
    });

    it('R11 - page has no inputs', () => {
      respond();
      expect(el().querySelectorAll('input, select, textarea, [contenteditable]').length).toBe(0);
      const labels = Array.from(el().querySelectorAll('button')).map((button) => text(button));
      expect(labels.filter((label) => label === 'Workout A' || label === 'Workout B').length).toBe(
        2,
      );
      expect(el().querySelectorAll('table button').length).toBe(0);
    });
  });

  it('R8 - flip reloads gym for the new person', async () => {
    const fixture = await openInApp(GymPage);
    http.expectOne(GYM).flush(GYM_BODY);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    (el.querySelectorAll('[aria-label="Workout"] button')[1] as HTMLButtonElement).click();
    fixture.detectChanges();

    TestBed.inject(PersonStore).select('marina');
    fixture.detectChanges();

    expect(el.querySelector('.workout-title')).toBeNull();
    expect(el.querySelector('[role="status"]')).not.toBeNull();
    const request = http.expectOne(GYM);
    expect(request.request.headers.get('X-Person')).toBe('marina');
    request.flush(GYM_BODY);
    fixture.detectChanges();
    expect(el.querySelector('[aria-pressed="true"]')?.textContent?.trim()).toBe('Workout A');
  });
});
