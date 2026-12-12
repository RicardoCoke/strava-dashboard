import { Component } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  TestRequest,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import {
  PlanIssue,
  PlanPreviewRequest,
  PlanPreviewResponse,
} from '../../core/api/plan-builder.models';
import { personInterceptor } from '../../core/interceptors/person.interceptor';
import { PersonStore } from '../../core/person/person.store';
import { trainingPlan } from '../../testing/training-plan-fixtures';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { PlanBuilderPage } from './plan-builder-page';
import { PlanBuilderShell } from './plan-builder-shell';
import { PREVIEW_DEBOUNCE_MS } from './plan-draft';

@Component({ selector: 'app-weekly-summary-bell', template: '' })
class BellStub {}

const PLAN = '/api/training-plan';
const PREVIEW = '/api/plan-builder/preview';

/** An invented answer for `weeks` empty weeks. */
function previewResponse(
  overrides: Partial<PlanPreviewResponse> = {},
  weeks = 16,
): PlanPreviewResponse {
  const day = { distanceKm: 0, amKm: null, pmKm: null };
  return {
    startDate: '2027-01-04',
    weeks: Array.from({ length: weeks }, () => ({
      distanceKm: 0,
      easyPercent: 0,
      subtPercent: 0,
      days: Array.from({ length: 7 }, () => day),
    })),
    issues: [],
    csv: 'EASY PACE\n0:05:38\n',
    fileName: 'training-plan-2027-04-25.csv',
    ...overrides,
  };
}

describe('PlanBuilderPage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<unknown>;

  beforeEach(() => {
    localStorage.clear();
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([personInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    TestBed.overrideComponent(PlanBuilderPage, {
      remove: { imports: [WeeklySummaryBell] },
      add: { imports: [BellStub] },
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
    vi.restoreAllMocks();
    localStorage.clear();
  });

  const el = () => fixture.nativeElement as HTMLElement;
  const text = (node: Element | null = el()) =>
    node?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const byLabel = <T extends HTMLElement>(label: string) =>
    el().querySelector<T>(`[aria-label="${label}"]`);
  const downloadButton = () =>
    el().querySelector<HTMLButtonElement>('.download-button') as HTMLButtonElement;

  function render(): void {
    TestBed.tick();
    fixture.detectChanges();
  }

  function create(shell = false): void {
    fixture = shell
      ? TestBed.createComponent(PlanBuilderShell)
      : TestBed.createComponent(PlanBuilderPage);
    render();
  }

  function answerPlan(body: object = trainingPlan(), status = 200): TestRequest {
    const request = http.expectOne(PLAN);
    request.flush(body, { status, statusText: 'x' });
    render();
    return request;
  }

  /** Waits out the debounce and returns the one preview request sent. */
  function nextPreview(): TestRequest {
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS);
    render();
    return http.expectOne(PREVIEW);
  }

  function answer(request: TestRequest, body: object = previewResponse()): void {
    request.flush(body);
    render();
  }

  function type(
    element: HTMLInputElement | HTMLSelectElement,
    value: string,
    event = 'input',
  ): void {
    element.value = value;
    element.dispatchEvent(new Event(event));
    render();
  }

  it('R14 - loading paces', () => {
    create();
    expect(text(el().querySelector('[role="status"]'))).toBe('Loading your current paces…');
    expect(el().querySelector('app-ring-spinner')).not.toBeNull();
    expect(el().querySelector('.card')).toBeNull();
    expect(text(el().querySelector('h1'))).toBe('Plan builder');
    answerPlan();
    answer(nextPreview());
  });

  it('R14 - sections in order and a fresh draft is all rest', () => {
    create();
    answerPlan();
    const headings = Array.from(el().querySelectorAll('.card h2')).map((h) => text(h));
    expect(headings.length).toBe(19);
    expect(headings.slice(0, 3)).toEqual(['Race', 'Paces', 'Week 1']);
    expect(headings.slice(-2)).toEqual(['Race week', 'Download']);
    expect(byLabel<HTMLSelectElement>('Week 1 Monday AM session')?.value).toBe('rest');
    answer(
      nextPreview(),
      previewResponse({
        startDate: null,
        csv: null,
        fileName: null,
        issues: [
          { week: null, day: null, slot: null, pace: null, message: 'Enter the race date.' },
        ],
      }),
    );
    expect(text(el().querySelector('.week-totals'))).toBe('0.00 km');
    expect(text(el().querySelector('.download p'))).toBe('Fix these before downloading:');
    expect(text(el().querySelector('.issues li'))).toBe('Enter the race date.');
    expect(text(el().querySelector('.race'))).toContain(
      'Enter the race date to see the start date.',
    );
  });

  it('R9 - paces come from the selected person and are editable', () => {
    create();
    const plan = answerPlan();
    expect(plan.request.headers.get('X-Person')).toBe('ricardo');
    expect(byLabel<HTMLInputElement>('Easy pace target')?.value).toBe('5:38');
    expect(byLabel<HTMLInputElement>('15K pace min')?.value).toBe('4:00');
    expect(byLabel<HTMLInputElement>('HM pace target')?.value).toBe('');
    expect(el().querySelector('.notice')).toBeNull();
    const first = nextPreview();
    expect((first.request.body as PlanPreviewRequest).paces[0]).toEqual({
      label: 'Easy',
      isRange: false,
      target: '5:38',
      min: '',
      max: '',
    });
    answer(first);
    type(byLabel<HTMLInputElement>('Easy pace target') as HTMLInputElement, '5:40');
    const edited = nextPreview();
    expect((edited.request.body as PlanPreviewRequest).paces[0].target).toBe('5:40');
    answer(edited);
  });

  it('R9 - unavailable plan gives blank rows and a notice', () => {
    create();
    answerPlan({ error: 'training_plan_not_configured', message: 'x' }, 404);
    expect(text(el().querySelector('.notice'))).toBe(
      "Your current plan's paces aren't available, so the table starts empty.",
    );
    expect(Array.from(el().querySelectorAll('.pace-label')).map((l) => text(l))).toEqual([
      'Easy',
      'HM',
    ]);
    answer(nextPreview());
  });

  it('R13 - marina gets her own paces and env variable', () => {
    TestBed.inject(PersonStore).select('marina');
    create();
    const plan = answerPlan(trainingPlan({ targetPaces: [] }));
    expect(plan.request.headers.get('X-Person')).toBe('marina');
    expect(el().querySelector('.notice')).toBeNull();
    expect(byLabel<HTMLInputElement>('Easy pace target')?.value).toBe('');
    expect(text(el())).not.toContain('5:38');
    answer(nextPreview());
    expect(text(el().querySelector('.env-line'))).toBe(
      'Set MARINA_TRAINING_PLAN_START_DATE=2027-01-04 in .env.',
    );
  });

  it('R2 - shows start date and the env line', () => {
    create();
    answerPlan();
    answer(nextPreview());
    expect(text(el().querySelector('.start'))).toBe('Week 1 starts Mon 4 Jan.');
    expect(text(el().querySelector('.env-line code'))).toBe('TRAINING_PLAN_START_DATE=2027-01-04');
    type(
      el().querySelector<HTMLInputElement>('input[type="date"]') as HTMLInputElement,
      '2027-04-25',
    );
    // The old start date belongs to another race date: hidden until the new answer.
    expect(el().querySelector('.start')).toBeNull();
    expect(el().querySelector('.race .empty')).toBeNull();
    const request = nextPreview();
    expect((request.request.body as PlanPreviewRequest).raceDate).toBe('2027-04-25');
    answer(request);
    expect(text(el().querySelector('.start'))).toBe('Week 1 starts Mon 4 Jan.');
  });

  it('R12 - a newer draft cancels the request in flight', () => {
    create();
    answerPlan();
    const first = nextPreview();
    type(byLabel<HTMLInputElement>('Week 1 Monday note') as HTMLInputElement, 'hilly');
    const second = nextPreview();
    expect(first.cancelled).toBe(true);
    answer(second);
    expect(downloadButton().disabled).toBe(false);
  });

  it('R12 - edits debounce into one request and nothing goes before the paces settle', () => {
    create();
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS * 2);
    http.expectNone(PREVIEW);
    answerPlan();
    answer(nextPreview());
    const note = byLabel<HTMLInputElement>('Week 1 Monday note') as HTMLInputElement;
    type(note, 'h');
    type(note, 'hi');
    type(note, 'hil');
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS - 1);
    http.expectNone(PREVIEW);
    expect(text(el().querySelector('.download [role="status"]'))).toBe('Updating…');
    expect(downloadButton().disabled).toBe(true);
    const request = nextPreview();
    expect((request.request.body as PlanPreviewRequest).weeks[0].days[0].note).toBe('hil');
    answer(request);
  });

  it('R5 - inputs follow the session type', () => {
    create();
    answerPlan();
    answer(nextPreview());
    const select = byLabel<HTMLSelectElement>('Week 1 Monday AM session') as HTMLSelectElement;
    expect(Array.from(select.options).map((o) => o.textContent?.trim())).toEqual([
      'Rest',
      'Easy',
      'Long',
      'SubT',
      'Race',
      'Bike',
      'Swim',
      'Gym',
    ]);
    type(select, 'easy', 'change');
    expect(byLabel('Week 1 Monday AM km')).not.toBeNull();
    type(byLabel<HTMLInputElement>('Week 1 Monday AM min') as HTMLInputElement, '50');
    type(select, 'subt', 'change');
    expect(byLabel('Week 1 Monday AM km')).toBeNull();
    expect(byLabel('Week 1 Monday AM WU/CD min')).not.toBeNull();
    expect(byLabel('Week 1 Monday AM reps')).not.toBeNull();
    expect(byLabel('Week 1 Monday AM min per rep')).not.toBeNull();
    type(select, 'bike', 'change');
    expect(byLabel<HTMLInputElement>('Week 1 Monday AM min')?.value).toBe('50');
    const request = nextPreview();
    expect((request.request.body as PlanPreviewRequest).weeks[0].days[0].am).toEqual({
      type: 'bike',
      km: null,
      minutes: 50,
      wuCdMinutes: null,
      reps: null,
      repMinutes: null,
    });
    answer(request);
    type(select, 'rest', 'change');
    expect(byLabel('Week 1 Monday AM min')).toBeNull();
    const rest = nextPreview();
    expect((rest.request.body as PlanPreviewRequest).weeks[0].days[0].am).toBeNull();
    answer(rest);
  });

  it('R6 - issues show at their slot, pace and in the download card', () => {
    create();
    answerPlan();
    const issues: PlanIssue[] = [
      { week: null, day: null, slot: null, pace: 'HM', message: 'Put the faster pace first.' },
      { week: 1, day: 'MONDAY', slot: 'am', pace: null, message: 'Enter km or minutes.' },
    ];
    answer(nextPreview(), previewResponse({ issues, csv: null, fileName: null }));
    expect(byLabel('Week 1 Monday AM session')?.getAttribute('aria-invalid')).toBe('true');
    expect(text(el().querySelector('.slot-issue'))).toBe('Enter km or minutes.');
    expect(text(el().querySelector('.pace-issue'))).toBe('Put the faster pace first.');
    const items = Array.from(el().querySelectorAll('.issues li')).map((li) => text(li));
    expect(items).toEqual([
      'HM pace: Put the faster pace first.',
      'Week 1 · Mon AM: Enter km or minutes.',
    ]);
    expect(downloadButton().disabled).toBe(true);
  });

  it('R8 - week totals and slot km come from the answer', () => {
    create();
    answerPlan();
    const response = previewResponse();
    response.weeks[0] = {
      distanceKm: 54.56,
      easyPercent: 90.48,
      subtPercent: 9.52,
      days: [{ distanceKm: 11.23, amKm: 11.23, pmKm: null }, ...response.weeks[0].days.slice(1)],
    };
    const select = byLabel<HTMLSelectElement>('Week 1 Monday AM session') as HTMLSelectElement;
    http.expectNone(PREVIEW);
    answer(nextPreview());
    type(select, 'easy', 'change');
    answer(nextPreview(), response);
    expect(text(el().querySelector('.week-totals'))).toBe('54.56 km · 90.48% easy · 9.52% subT');
    expect(text(el().querySelector('.day-km'))).toBe('11.23 km');
    expect(text(el().querySelector('.slot-km'))).toBe('11.23 km');
  });

  it('R11 - download enabled only for a current clean preview and saves the csv as given', async () => {
    create();
    answerPlan();
    const request = nextPreview();
    expect(downloadButton().disabled).toBe(true);
    answer(request);
    expect(downloadButton().disabled).toBe(false);
    const blobs: Blob[] = [];
    const createUrl = vi.fn((blob: Blob) => {
      blobs.push(blob);
      return 'blob:plan';
    });
    const revokeUrl = vi.fn();
    Object.assign(URL, { createObjectURL: createUrl, revokeObjectURL: revokeUrl });
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.download).toBe('training-plan-2027-04-25.csv');
      expect(this.href).toBe('blob:plan');
    });
    downloadButton().click();
    expect(click).toHaveBeenCalledTimes(1);
    expect(revokeUrl).toHaveBeenCalledWith('blob:plan');
    expect(await blobs[0].text()).toBe('EASY PACE\n0:05:38\n');
    expect(blobs[0].type).toBe('text/csv;charset=utf-8');
    http.expectNone(PREVIEW);
    expect(localStorage.length).toBe(0);
  });

  it('R14 - preview error shows retry', () => {
    create();
    answerPlan();
    nextPreview().flush(
      { error: 'internal_error', message: 'x' },
      { status: 500, statusText: 'x' },
    );
    render();
    expect(text(el().querySelector('.download [role="alert"]'))).toBe(
      "Couldn't work out the plan.",
    );
    expect(downloadButton().disabled).toBe(true);
    (el().querySelector('.download .retry:not(.download-button)') as HTMLButtonElement).click();
    render();
    expect(text(el().querySelector('.download [role="status"]'))).toBe('Updating…');
    answer(http.expectOne(PREVIEW));
    expect(downloadButton().disabled).toBe(false);
  });

  it('R3 - week count applies on change, rejects bad values and asks before removing entries', () => {
    create();
    answerPlan();
    answer(nextPreview());
    const weeks = el().querySelector<HTMLInputElement>(
      '.race input[type="number"]',
    ) as HTMLInputElement;
    const cards = () => el().querySelectorAll('app-week-card').length;
    type(weeks, '31', 'change');
    expect(text(el().querySelector('.field-issue'))).toBe('Enter 1 to 30 weeks.');
    expect(cards()).toBe(16);
    expect(el().querySelector('.week-totals')).not.toBeNull();
    type(weeks, '18', 'change');
    expect(el().querySelector('.field-issue')).toBeNull();
    expect(cards()).toBe(18);
    // The 16-week answer's numbers and start date don't fit 18 weeks, even when the next preview fails.
    nextPreview().flush({}, { status: 500, statusText: 'x' });
    render();
    expect(el().querySelector('.week-totals')).toBeNull();
    expect(el().querySelector('.start')).toBeNull();
    (el().querySelector('.download .retry:not(.download-button)') as HTMLButtonElement).click();
    render();
    answer(http.expectOne(PREVIEW), previewResponse({ startDate: '2026-12-21' }, 18));
    expect(el().querySelector('.week-totals')).not.toBeNull();
    expect(text(el().querySelector('.env-line code'))).toBe('TRAINING_PLAN_START_DATE=2026-12-21');
    type(byLabel<HTMLInputElement>('Week 1 Monday note') as HTMLInputElement, 'hilly');
    answer(nextPreview(), previewResponse({}, 18));
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    type(weeks, '16', 'change');
    expect(confirm).toHaveBeenCalledWith('Remove the first 2 weeks and everything in them?');
    expect(cards()).toBe(18);
    expect(weeks.value).toBe('18');
    type(weeks, '17', 'change');
    expect(confirm).toHaveBeenLastCalledWith('Remove the first week and everything in it?');
    expect(cards()).toBe(18);
    confirm.mockReturnValue(true);
    type(weeks, '16', 'change');
    expect(cards()).toBe(16);
    expect(byLabel<HTMLInputElement>('Week 1 Monday note')?.value).toBe('');
    answer(nextPreview());
  });

  it('R4 - copy previous week asks before replacing entries', () => {
    create();
    answerPlan();
    answer(nextPreview());
    type(byLabel<HTMLInputElement>('Week 1 Monday note') as HTMLInputElement, 'hilly');
    const copy = byLabel<HTMLButtonElement>('Copy Week 1 into Week 2') as HTMLButtonElement;
    expect(byLabel('Copy Week 15 into Race week')).not.toBeNull();
    const confirm = vi.spyOn(window, 'confirm');
    copy.click();
    render();
    expect(confirm).not.toHaveBeenCalled();
    expect(byLabel<HTMLInputElement>('Week 2 Monday note')?.value).toBe('hilly');
    confirm.mockReturnValue(false);
    copy.click();
    render();
    expect(confirm).toHaveBeenCalledWith('Replace Week 2 with a copy of Week 1?');
    answer(nextPreview());
  });

  it('R13 - flip starts a fresh builder', () => {
    create(true);
    answerPlan();
    type(byLabel<HTMLInputElement>('Week 1 Monday note') as HTMLInputElement, 'hilly');
    TestBed.inject(PersonStore).select('marina');
    render();
    const plan = http.expectOne(PLAN);
    expect(plan.request.headers.get('X-Person')).toBe('marina');
    plan.flush(trainingPlan({ targetPaces: [] }));
    render();
    expect(byLabel<HTMLInputElement>('Week 1 Monday note')?.value).toBe('');
    // Only the new page's preview: the old page's pending one was dropped with it.
    const request = nextPreview();
    expect(request.request.headers.get('X-Person')).toBe('marina');
    answer(request);
  });
});
