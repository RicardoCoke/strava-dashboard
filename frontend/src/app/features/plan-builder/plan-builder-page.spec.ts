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
  DraftDay,
  DraftSession,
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
import { PREVIEW_DEBOUNCE_MS, emptyWeek, initialPaces } from './plan-draft';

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

/** A session with only the given fields set. */
function session(fields: Partial<DraftSession> & Pick<DraftSession, 'type'>): DraftSession {
  return { km: null, minutes: null, wuCdMinutes: null, reps: null, repMinutes: null, ...fields };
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
  const input = (label: string) => byLabel<HTMLInputElement>(label) as HTMLInputElement;
  const select = (label: string) => byLabel<HTMLSelectElement>(label) as HTMLSelectElement;
  const downloadButton = () =>
    el().querySelector<HTMLButtonElement>('.download-button') as HTMLButtonElement;
  const weeksInput = () =>
    el().querySelector<HTMLInputElement>('.race input[type="number"]') as HTMLInputElement;
  const singleWeeksButton = () =>
    el().querySelector<HTMLButtonElement>('.single-weeks') as HTMLButtonElement;
  const headings = () => Array.from(el().querySelectorAll('.card h2')).map((h) => text(h));
  const issueItems = () => Array.from(el().querySelectorAll('.issues li')).map((li) => text(li));
  const body = (request: TestRequest) => request.request.body as PlanPreviewRequest;

  /** The week card with this heading; fails the test when there's none. */
  function card(heading: string): HTMLElement {
    const found = Array.from(el().querySelectorAll<HTMLElement>('app-week-card')).find(
      (c) => text(c.querySelector('h2')) === heading,
    );
    expect(found, heading).toBeDefined();
    return found as HTMLElement;
  }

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

  /** A fresh page with its paces and first preview answered. */
  function ready(): void {
    create();
    answerPlan();
    answer(nextPreview());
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

  function click(element: Element | null): void {
    (element as HTMLButtonElement).click();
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
    expect(headings()).toEqual(['Race', 'Paces', 'Typical week', 'Race week', 'Download']);
    expect(select('Typical week Monday AM session').value).toBe('rest');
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
    expect(text(card('Race week').querySelector('.week-totals'))).toBe('0.00 km');
    expect(text(el().querySelector('.download p'))).toBe('Fix these before downloading:');
    expect(issueItems()).toEqual(['Enter the race date.']);
    expect(text(el().querySelector('.race'))).toContain(
      'Enter the race date to see the start date.',
    );
  });

  it('R9 - paces come from the selected person and are editable', () => {
    create();
    const plan = answerPlan();
    expect(plan.request.headers.get('X-Person')).toBe('ricardo');
    expect(input('Easy pace target').value).toBe('5:38');
    expect(input('15K pace min').value).toBe('4:00');
    expect(input('HM pace target').value).toBe('');
    expect(el().querySelector('.notice')).toBeNull();
    const first = nextPreview();
    expect(body(first).paces[0]).toEqual({
      label: 'Easy',
      isRange: false,
      target: '5:38',
      min: '',
      max: '',
    });
    answer(first);
    type(input('Easy pace target'), '5:40');
    const edited = nextPreview();
    expect(body(edited).paces[0].target).toBe('5:40');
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

  it('029 R1 - pace table has min target max headings, order and the explanation', () => {
    create();
    answerPlan();
    const head = el().querySelector('.pace-head') as HTMLElement;
    expect(head.getAttribute('aria-hidden')).toBe('true');
    expect(Array.from(head.children).map((c) => text(c))).toEqual(['', 'Min', 'Target', 'Max']);
    const explain = el().querySelector('.explain');
    expect(text(explain)).toBe(
      'Min is the fastest end of the range, Max the slowest. Easy has only a target.',
    );
    expect(explain?.nextElementSibling).toBe(head);
    const rowInputs = (label: string) =>
      Array.from(
        Array.from(el().querySelectorAll('.pace-row'))
          .find((row) => text(row.querySelector('.pace-label')) === label)
          ?.querySelectorAll('input') ?? [],
      ).map((i) => i.getAttribute('aria-label'));
    expect(rowInputs('15K')).toEqual(['15K pace min', '15K pace target', '15K pace max']);
    expect(rowInputs('Easy')).toEqual(['Easy pace target']);
    expect(input('Easy pace target').classList).toContain('target');
    answer(nextPreview());
    type(input('HM pace max'), '4:20');
    const request = nextPreview();
    expect(body(request).paces.find((pace) => pace.label === 'HM')?.max).toBe('4:20');
    answer(request);
  });

  it('R13 - marina gets her own paces and env variable', () => {
    TestBed.inject(PersonStore).select('marina');
    create();
    const plan = answerPlan(trainingPlan({ targetPaces: [] }));
    expect(plan.request.headers.get('X-Person')).toBe('marina');
    expect(el().querySelector('.notice')).toBeNull();
    expect(input('Easy pace target').value).toBe('');
    expect(text(el())).not.toContain('5:38');
    answer(nextPreview());
    expect(text(el().querySelector('.env-line'))).toBe(
      'Set MARINA_TRAINING_PLAN_START_DATE=2027-01-04 in .env.',
    );
  });

  it('R2 - shows start date and the env line', () => {
    ready();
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
    expect(body(request).raceDate).toBe('2027-04-25');
    answer(request);
    expect(text(el().querySelector('.start'))).toBe('Week 1 starts Mon 4 Jan.');
  });

  it('R12 - a newer draft cancels the request in flight', () => {
    create();
    answerPlan();
    const first = nextPreview();
    type(input('Typical week Monday note'), 'hilly');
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
    // A fresh page sends what 027 sent: no race date, the plan's paces and 16 empty weeks (029 AC10.3).
    const first = nextPreview();
    expect(body(first)).toEqual({
      raceDate: '',
      paces: initialPaces(trainingPlan().targetPaces),
      weeks: Array.from({ length: 16 }, emptyWeek),
    });
    answer(first);
    const note = input('Typical week Monday note');
    type(note, 'h');
    type(note, 'hi');
    type(note, 'hil');
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS - 1);
    http.expectNone(PREVIEW);
    expect(text(el().querySelector('.download [role="status"]'))).toBe('Updating…');
    expect(downloadButton().disabled).toBe(true);
    const request = nextPreview();
    expect(body(request).weeks[0].days[0].note).toBe('hil');
    answer(request);
  });

  it('R5 - inputs follow the session type', () => {
    ready();
    const slot = select('Typical week Monday AM session');
    expect(Array.from(slot.options).map((o) => o.textContent?.trim())).toEqual([
      'Rest',
      'Easy',
      'Long',
      'SubT',
      'Race',
      'Bike',
      'Swim',
      'Gym',
    ]);
    type(slot, 'easy', 'change');
    expect(byLabel('Typical week Monday AM km')).not.toBeNull();
    type(input('Typical week Monday AM min'), '50');
    type(slot, 'subt', 'change');
    expect(byLabel('Typical week Monday AM km')).toBeNull();
    expect(byLabel('Typical week Monday AM WU/CD min')).not.toBeNull();
    expect(byLabel('Typical week Monday AM reps')).not.toBeNull();
    expect(byLabel('Typical week Monday AM min per rep')).not.toBeNull();
    type(slot, 'bike', 'change');
    expect(input('Typical week Monday AM min').value).toBe('50');
    const request = nextPreview();
    expect(body(request).weeks[0].days[0].am).toEqual(session({ type: 'bike', minutes: 50 }));
    answer(request);
    type(slot, 'rest', 'change');
    expect(byLabel('Typical week Monday AM min')).toBeNull();
    const rest = nextPreview();
    expect(body(rest).weeks[0].days[0].am).toBeNull();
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
    expect(byLabel('Typical week Monday AM session')?.getAttribute('aria-invalid')).toBe('true');
    expect(text(el().querySelector('.slot-issue'))).toBe('Enter km or minutes.');
    expect(text(el().querySelector('.pace-issue'))).toBe('Put the faster pace first.');
    expect(issueItems()).toEqual([
      'HM pace: Put the faster pace first.',
      'Typical week · Mon AM: Enter km or minutes.',
    ]);
    expect(downloadButton().disabled).toBe(true);
  });

  it('029 R7 - problems in unchanged weeks show once on the typical week', () => {
    create();
    answerPlan();
    const message = 'Enter km or minutes.';
    const tueAm = Array.from({ length: 15 }, (_, i): PlanIssue => ({
      week: i + 1,
      day: 'TUESDAY',
      slot: 'am',
      pace: null,
      message,
    }));
    answer(nextPreview(), previewResponse({ issues: tueAm, csv: null, fileName: null }));
    const typical = card('Typical week');
    expect(Array.from(typical.querySelectorAll('.slot-issue')).map((p) => text(p))).toEqual([
      message,
    ]);
    expect(byLabel('Typical week Tuesday AM session')?.getAttribute('aria-invalid')).toBe('true');
    expect(issueItems()).toEqual([`Typical week · Tue AM: ${message}`]);
    click(singleWeeksButton());
    // Weeks that follow the typical week show no markers of their own.
    expect(el().querySelectorAll('.slot-issue').length).toBe(1);
    expect(el().querySelectorAll('select[aria-invalid="true"]').length).toBe(1);
    type(input('Week 3 Monday note'), 'hilly');
    const wedPm: PlanIssue = { week: 3, day: 'WEDNESDAY', slot: 'pm', pace: null, message };
    const race: PlanIssue = {
      week: 16,
      day: 'SUNDAY',
      slot: 'am',
      pace: null,
      message: 'Put the race on race day.',
    };
    answer(
      nextPreview(),
      previewResponse({ issues: [...tueAm, wedPm, race], csv: null, fileName: null }),
    );
    expect(issueItems()).toEqual([
      `Typical week · Tue AM: ${message}`,
      `Week 3 · Tue AM: ${message}`,
      `Week 3 · Wed PM: ${message}`,
      'Race week · Sun AM: Put the race on race day.',
    ]);
    expect(card('Typical week').querySelectorAll('.slot-issue').length).toBe(1);
    expect(card('Week 3').querySelectorAll('.slot-issue').length).toBe(2);
    expect(card('Race week').querySelectorAll('.slot-issue').length).toBe(1);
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
    const slot = select('Typical week Monday AM session');
    http.expectNone(PREVIEW);
    answer(nextPreview());
    type(slot, 'easy', 'change');
    answer(nextPreview(), response);
    expect(text(el().querySelector('.week-totals'))).toBe('54.56 km · 90.48% easy · 9.52% subT');
    expect(text(el().querySelector('.day-km'))).toBe('11.23 km');
    expect(text(el().querySelector('.slot-km'))).toBe('11.23 km');
  });

  it("029 R2 - typical week shows the first unchanged week's numbers", () => {
    ready();
    click(singleWeeksButton());
    type(input('Week 1 Monday note'), 'hilly');
    const response = previewResponse();
    response.weeks[0] = { ...response.weeks[0], distanceKm: 99 };
    response.weeks[1] = { ...response.weeks[1], distanceKm: 12.5 };
    answer(nextPreview(), response);
    expect(text(card('Typical week').querySelector('.week-totals'))).toBe('12.50 km');
    expect(text(card('Week 1').querySelector('.week-totals'))).toBe('99.00 km');
    // Once every week before race week is Changed, the typical week isn't sent and has no numbers.
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    type(weeksInput(), '2', 'change');
    type(input('Week 1 Monday note'), 'flat');
    answer(nextPreview(), previewResponse({}, 2));
    const typical = card('Typical week');
    expect(typical.querySelector('.week-totals')).toBeNull();
    expect(text(typical.querySelector('.day-km'))).toBe('');
    expect(text(card('Week 1').querySelector('.week-totals'))).toBe('0.00 km');
    // No week follows the typical week, so editing it changes nothing that is sent.
    type(input('Typical week Monday note'), 'unused');
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS);
    http.expectNone(PREVIEW);
    expect(downloadButton().disabled).toBe(false);
  });

  it('029 R2 - typical week card is all rest and has no copy or back button', () => {
    ready();
    click(singleWeeksButton());
    const typical = card('Typical week');
    const selects = Array.from(typical.querySelectorAll('select'));
    expect(selects.length).toBe(14);
    expect(selects.every((s) => s.value === 'rest')).toBe(true);
    const notes = Array.from(typical.querySelectorAll<HTMLInputElement>('.day-note'));
    expect(notes.map((note) => note.value)).toEqual(Array<string>(7).fill(''));
    expect(byLabel('Typical week Tuesday AM session')).not.toBeNull();
    expect(typical.querySelector('.week-actions button')).toBeNull();
    expect(typical.querySelector('.changed-tag')).toBeNull();
  });

  it('029 R2 - typical week fills every week before race week', () => {
    ready();
    type(select('Typical week Wednesday AM session'), 'easy', 'change');
    type(input('Typical week Wednesday AM min'), '50');
    const request = nextPreview();
    const weeks = body(request).weeks;
    expect(weeks.length).toBe(16);
    const easy50 = session({ type: 'easy', minutes: 50 });
    expect(weeks.slice(0, 15).every((week) => week.days[2].am !== null)).toBe(true);
    weeks.slice(0, 15).forEach((week) => expect(week.days[2].am).toEqual(easy50));
    expect(weeks[15].days[2].am).toBeNull();
    answer(request);
  });

  it('029 R2 - one week hides the typical week and the single weeks button', () => {
    ready();
    type(input('Typical week Monday note'), 'hilly');
    answer(nextPreview());
    const confirm = vi.spyOn(window, 'confirm');
    type(weeksInput(), '1', 'change');
    expect(confirm).not.toHaveBeenCalled();
    expect(headings()).toEqual(['Race', 'Paces', 'Race week', 'Download']);
    expect(el().querySelector('.single-weeks')).toBeNull();
    const one = nextPreview();
    expect(body(one).weeks.length).toBe(1);
    answer(one, previewResponse({}, 1));
    type(weeksInput(), '16', 'change');
    expect(input('Typical week Monday note').value).toBe('hilly');
    const back = nextPreview();
    expect(body(back).weeks.map((week) => week.days[0].note)).toEqual([
      ...Array<string>(15).fill('hilly'),
      '',
    ]);
    answer(back);
  });

  it('029 R3 - race week is its own card and starts empty', () => {
    ready();
    expect(select('Race week Sunday AM session').value).toBe('rest');
    expect(input('Race week Monday note').value).toBe('');
    type(input('Typical week Monday note'), 'hilly');
    const typicalEdit = nextPreview();
    expect(body(typicalEdit).weeks[15].days[0].note).toBe('');
    answer(typicalEdit);
    type(select('Race week Sunday AM session'), 'race', 'change');
    type(input('Race week Sunday AM km'), '42.2');
    const raceEdit = nextPreview();
    expect(body(raceEdit).weeks[15].days[6].am).toEqual(session({ type: 'race', km: 42.2 }));
    expect(body(raceEdit).weeks[14].days[6].am).toBeNull();
    answer(raceEdit);
    click(singleWeeksButton());
    const race = card('Race week');
    expect(race.querySelector('.week-actions button')).toBeNull();
    expect(race.querySelector('.changed-tag')).toBeNull();
    expect(el().querySelector('[aria-label$="into Race week"]')).toBeNull();
    type(weeksInput(), '10', 'change');
    expect(input('Race week Sunday AM km').value).toBe('42.2');
    answer(nextPreview(), previewResponse({}, 10));
  });

  it('029 R4 - change single weeks opens week 1 to week n-1 showing the typical week', () => {
    ready();
    const button = singleWeeksButton();
    expect(text(button)).toBe('Change single weeks');
    expect(button.getAttribute('aria-expanded')).toBe('false');
    expect(headings()).not.toContain('Week 1');
    type(input('Typical week Monday note'), 'hilly');
    const response = previewResponse();
    response.weeks[4] = { ...response.weeks[4], distanceKm: 7.5 };
    answer(nextPreview(), response);
    click(button);
    expect(text(button)).toBe('Hide single weeks');
    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(headings().slice(3, -2)).toEqual(Array.from({ length: 15 }, (_, i) => `Week ${i + 1}`));
    expect(input('Week 5 Monday note').value).toBe('hilly');
    expect(text(card('Week 5').querySelector('.week-totals'))).toBe('7.50 km');
    expect(text(card('Week 4').querySelector('.week-totals'))).toBe('0.00 km');
    // Opening sends nothing.
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS);
    http.expectNone(PREVIEW);
    type(input('Week 2 Monday note'), 'flat');
    answer(nextPreview());
    // Closing sends nothing either, and a Changed week stays Changed while the list is closed.
    click(button);
    expect(headings()).not.toContain('Week 1');
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS);
    http.expectNone(PREVIEW);
    click(button);
    expect(card('Week 2').querySelector('.changed-tag')).not.toBeNull();
    expect(input('Week 2 Monday note').value).toBe('flat');
    vi.advanceTimersByTime(PREVIEW_DEBOUNCE_MS);
    http.expectNone(PREVIEW);
  });

  it('029 R5 - editing a week marks it changed until back to typical week', () => {
    ready();
    click(singleWeeksButton());
    expect(card('Week 3').querySelector('.changed-tag')).toBeNull();
    type(input('Week 3 Monday note'), 'x');
    expect(text(card('Week 3').querySelector('.changed-tag'))).toBe('Changed');
    expect(byLabel('Put Week 3 back to the typical week')).not.toBeNull();
    const notes = (request: TestRequest) =>
      body(request)
        .weeks.slice(0, 4)
        .map((week) => week.days[0].note);
    const edited = nextPreview();
    expect(notes(edited)).toEqual(['', '', 'x', '']);
    answer(edited);
    // Typed back to match the typical week, it stays Changed: typical edits don't reach it.
    type(input('Week 3 Monday note'), '');
    type(input('Typical week Monday note'), 'hilly');
    const typicalEdit = nextPreview();
    expect(notes(typicalEdit)).toEqual(['hilly', 'hilly', '', 'hilly']);
    answer(typicalEdit);
    expect(card('Week 3').querySelector('.changed-tag')).not.toBeNull();
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    click(byLabel('Put Week 3 back to the typical week'));
    expect(confirm).toHaveBeenCalledWith('Put Week 3 back to the typical week?');
    expect(card('Week 3').querySelector('.changed-tag')).not.toBeNull();
    confirm.mockReturnValue(true);
    click(byLabel('Put Week 3 back to the typical week'));
    expect(card('Week 3').querySelector('.changed-tag')).toBeNull();
    expect(byLabel('Put Week 3 back to the typical week')).toBeNull();
    expect(input('Week 3 Monday note').value).toBe('hilly');
    const back = nextPreview();
    expect(notes(back)).toEqual(['hilly', 'hilly', 'hilly', 'hilly']);
    answer(back);
  });

  it('029 R5 - typical week edits skip changed weeks', () => {
    ready();
    type(
      el().querySelector<HTMLInputElement>('input[type="date"]') as HTMLInputElement,
      '2027-04-25',
    );
    type(weeksInput(), '3', 'change');
    type(input('Typical week Tuesday note'), 'hilly route');
    type(select('Typical week Tuesday AM session'), 'subt', 'change');
    type(input('Typical week Tuesday AM WU/CD min'), '25');
    type(input('Typical week Tuesday AM reps'), '3');
    type(input('Typical week Tuesday AM min per rep'), '10');
    type(select('Typical week Wednesday AM session'), 'easy', 'change');
    type(input('Typical week Wednesday AM min'), '50');
    click(singleWeeksButton());
    type(select('Week 2 Thursday AM session'), 'easy', 'change');
    type(input('Week 2 Thursday AM km'), '10');
    type(select('Race week Sunday AM session'), 'race', 'change');
    type(input('Race week Sunday AM km'), '42.2');
    const e2 = nextPreview();
    // The E2 request of the spec's Backend API section.
    const rest: DraftDay = { note: '', am: null, pm: null };
    const typical: DraftDay[] = [
      rest,
      {
        note: 'hilly route',
        am: session({ type: 'subt', wuCdMinutes: 25, reps: 3, repMinutes: 10 }),
        pm: null,
      },
      { note: '', am: session({ type: 'easy', minutes: 50 }), pm: null },
      rest,
      rest,
      rest,
      rest,
    ];
    const week2 = typical.map((day, i) =>
      i === 3 ? { note: '', am: session({ type: 'easy', km: 10 }), pm: null } : day,
    );
    const race = [rest, rest, rest, rest, rest, rest];
    expect(body(e2).raceDate).toBe('2027-04-25');
    expect(body(e2).weeks).toEqual([
      { days: typical },
      { days: week2 },
      { days: [...race, { note: '', am: session({ type: 'race', km: 42.2 }), pm: null }] },
    ]);
    answer(e2, previewResponse({}, 3));
    type(input('Typical week Wednesday AM min'), '60');
    const edited = nextPreview();
    expect(body(edited).weeks[0].days[2].am?.minutes).toBe(60);
    expect(body(edited).weeks[1].days[2].am?.minutes).toBe(50);
    expect(body(edited).weeks[1].days[3].am?.km).toBe(10);
    answer(edited, previewResponse({}, 3));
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
    const linkClick = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.download).toBe('training-plan-2027-04-25.csv');
      expect(this.href).toBe('blob:plan');
    });
    downloadButton().click();
    expect(linkClick).toHaveBeenCalledTimes(1);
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
    click(el().querySelector('.download .retry:not(.download-button)'));
    expect(text(el().querySelector('.download [role="status"]'))).toBe('Updating…');
    answer(http.expectOne(PREVIEW));
    expect(downloadButton().disabled).toBe(false);
  });

  it('R3 - week count applies on change, rejects bad values and asks before removing entries', () => {
    ready();
    const weeks = weeksInput();
    // The typical week, Week 1 … N-1 and the race week.
    const cards = () => el().querySelectorAll('app-week-card').length;
    click(singleWeeksButton());
    type(weeks, '31', 'change');
    expect(text(el().querySelector('.field-issue'))).toBe('Enter 1 to 30 weeks.');
    expect(cards()).toBe(17);
    expect(el().querySelector('.week-totals')).not.toBeNull();
    type(weeks, '18', 'change');
    expect(el().querySelector('.field-issue')).toBeNull();
    expect(cards()).toBe(19);
    // The 16-week answer's numbers and start date don't fit 18 weeks, even when the next preview fails.
    nextPreview().flush({}, { status: 500, statusText: 'x' });
    render();
    expect(el().querySelector('.week-totals')).toBeNull();
    expect(el().querySelector('.start')).toBeNull();
    click(el().querySelector('.download .retry:not(.download-button)'));
    answer(http.expectOne(PREVIEW), previewResponse({ startDate: '2026-12-21' }, 18));
    expect(el().querySelector('.week-totals')).not.toBeNull();
    expect(text(el().querySelector('.env-line code'))).toBe('TRAINING_PLAN_START_DATE=2026-12-21');
    type(input('Week 1 Monday note'), 'hilly');
    answer(nextPreview(), previewResponse({}, 18));
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    type(weeks, '16', 'change');
    expect(confirm).toHaveBeenCalledWith('Remove the first 2 weeks and everything in them?');
    expect(cards()).toBe(19);
    expect(weeks.value).toBe('18');
    type(weeks, '17', 'change');
    expect(confirm).toHaveBeenLastCalledWith('Remove the first week and everything in it?');
    expect(cards()).toBe(19);
    confirm.mockReturnValue(true);
    type(weeks, '16', 'change');
    expect(cards()).toBe(17);
    expect(input('Week 1 Monday note').value).toBe('');
    answer(nextPreview());
  });

  it('029 R9 - only removing a changed week asks', () => {
    ready();
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    type(weeksInput(), '10', 'change');
    expect(confirm).not.toHaveBeenCalled();
    answer(nextPreview(), previewResponse({}, 10));
    click(singleWeeksButton());
    type(input('Week 1 Monday note'), 'hilly');
    answer(nextPreview(), previewResponse({}, 10));
    // Growing adds weeks that follow the typical week at the Week 1 end; the Changed week moves up.
    type(weeksInput(), '12', 'change');
    expect(input('Week 3 Monday note').value).toBe('hilly');
    expect(card('Week 3').querySelector('.changed-tag')).not.toBeNull();
    expect(card('Week 1').querySelector('.changed-tag')).toBeNull();
    const grown = nextPreview();
    expect(body(grown).weeks.map((week) => week.days[0].note)).toEqual([
      '',
      '',
      'hilly',
      ...Array<string>(9).fill(''),
    ]);
    answer(grown, previewResponse({}, 12));
    type(weeksInput(), '11', 'change');
    expect(confirm).not.toHaveBeenCalled();
    expect(input('Week 2 Monday note').value).toBe('hilly');
    answer(nextPreview(), previewResponse({}, 11));
  });

  it('R4 - copy previous week asks before replacing entries', () => {
    ready();
    click(singleWeeksButton());
    type(input('Week 1 Monday note'), 'hilly');
    const copy = byLabel<HTMLButtonElement>('Copy Week 1 into Week 2') as HTMLButtonElement;
    const confirm = vi.spyOn(window, 'confirm');
    click(copy);
    expect(confirm).not.toHaveBeenCalled();
    expect(input('Week 2 Monday note').value).toBe('hilly');
    expect(card('Week 2').querySelector('.changed-tag')).not.toBeNull();
    confirm.mockReturnValue(false);
    click(copy);
    expect(confirm).toHaveBeenCalledWith('Replace Week 2 with a copy of Week 1?');
    // A deep copy: editing Week 1 afterwards leaves Week 2 alone.
    type(input('Week 1 Monday note'), 'flat');
    expect(input('Week 2 Monday note').value).toBe('hilly');
    answer(nextPreview());
  });

  it('029 R6 - copy previous week only in the list and asks only for changed weeks', () => {
    ready();
    const copies = () =>
      Array.from(el().querySelectorAll('.week-actions button')).filter(
        (button) => text(button) === 'Copy previous week',
      );
    expect(copies().length).toBe(0);
    click(singleWeeksButton());
    expect(copies().map((button) => button.getAttribute('aria-label'))).toEqual(
      Array.from({ length: 14 }, (_, i) => `Copy Week ${i + 1} into Week ${i + 2}`),
    );
    expect(card('Typical week').querySelector('.week-actions button')).toBeNull();
    expect(card('Week 1').querySelector('.week-actions button')).toBeNull();
    expect(card('Race week').querySelector('.week-actions button')).toBeNull();
    // Copying a week that follows the typical week freezes the typical entries, without asking.
    type(input('Typical week Monday note'), 'hilly');
    const confirm = vi.spyOn(window, 'confirm');
    click(byLabel('Copy Week 4 into Week 5'));
    expect(confirm).not.toHaveBeenCalled();
    type(input('Typical week Monday note'), 'flat');
    expect(input('Week 5 Monday note').value).toBe('hilly');
    expect(input('Week 4 Monday note').value).toBe('flat');
    answer(nextPreview());
  });

  it('029 R8 - day column headings and slot labels', () => {
    ready();
    click(singleWeeksButton());
    const heads = Array.from(el().querySelectorAll('.day-head'));
    expect(heads.length).toBe(17);
    for (const head of heads) {
      expect(head.getAttribute('aria-hidden')).toBe('true');
      expect(Array.from(head.children).map((c) => text(c))).toEqual([
        'Day',
        'Note',
        'AM',
        'PM',
        'km',
      ]);
    }
    const typical = card('Typical week');
    const row = typical.querySelector('.day-row') as HTMLElement;
    for (const slot of ['am', 'pm']) {
      const label = row.querySelector(`.${slot} .slot-label`);
      expect(text(label)).toBe(slot.toUpperCase());
      expect(label?.getAttribute('aria-hidden')).toBe('true');
    }
    expect(typical.querySelectorAll('.slot-label').length).toBe(14);
    expect(byLabel('Typical week Monday AM session')).not.toBeNull();
    expect(byLabel('Week 1 Sunday PM session')).not.toBeNull();
  });

  it('029 R11 - sections in order', () => {
    ready();
    click(singleWeeksButton());
    expect(headings()).toEqual([
      'Race',
      'Paces',
      'Typical week',
      ...Array.from({ length: 15 }, (_, i) => `Week ${i + 1}`),
      'Race week',
      'Download',
    ]);
    const button = singleWeeksButton();
    expect(text(button.previousElementSibling?.querySelector('h2') ?? null)).toBe('Typical week');
    expect(text(button.nextElementSibling?.querySelector('h2') ?? null)).toBe('Week 1');
    type(weeksInput(), '1', 'change');
    expect(headings()).toEqual(['Race', 'Paces', 'Race week', 'Download']);
    answer(nextPreview(), previewResponse({}, 1));
  });

  it('R13 - flip starts a fresh builder', () => {
    create(true);
    answerPlan();
    type(input('Typical week Monday note'), 'hilly');
    TestBed.inject(PersonStore).select('marina');
    render();
    const plan = http.expectOne(PLAN);
    expect(plan.request.headers.get('X-Person')).toBe('marina');
    plan.flush(trainingPlan({ targetPaces: [] }));
    render();
    expect(input('Typical week Monday note').value).toBe('');
    // Only the new page's preview: the old page's pending one was dropped with it.
    const request = nextPreview();
    expect(request.request.headers.get('X-Person')).toBe('marina');
    answer(request);
  });
});
