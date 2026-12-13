import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Subject, catchError, map, of, skip, switchMap } from 'rxjs';
import { CalendarResponse, isCalendarResponse } from '../../core/api/calendar.models';
import { CalendarService } from '../../core/api/calendar.service';
import { RunWeatherDay } from '../../core/api/run-weather.models';
import { RunWeatherService } from '../../core/api/run-weather.service';
import { SyncStore } from '../../core/sync/sync.store';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { CalendarWeek } from './calendar-week/calendar-week';
import { calendarRows } from './calendar.view';

const WEEKS_STEP = 12;

type CalendarState =
  | { kind: 'loading' }
  | { kind: 'error' }
  | { kind: 'loaded'; data: CalendarResponse; weeks: number };

/** visible: spinner first; quiet: after a sync, keeps the rows; more: "Load older weeks". */
interface CalendarRequest {
  weeks: number;
  mode: 'visible' | 'quiet' | 'more';
}

/** Runs week by week, newest on top, with the week's totals and the forecast (feature 031). */
@Component({
  selector: 'app-calendar-page',
  imports: [CalendarWeek, NavMenu, PersonSwitch, RingSpinner, WeeklySummaryBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [SyncStore],
  templateUrl: './calendar-page.html',
  styleUrl: './calendar-page.scss',
})
export class CalendarPage implements OnInit {
  private readonly service = inject(CalendarService);
  private readonly sync = inject(SyncStore);
  private readonly requests = new Subject<CalendarRequest>();

  protected readonly state = signal<CalendarState>({ kind: 'loading' });
  protected readonly loadingMore = signal(false);
  protected readonly moreFailed = signal(false);
  // A separate request: a slow or failed forecast only leaves the days without weather.
  protected readonly weather = toSignal(
    inject(RunWeatherService)
      .getRunWeather()
      .pipe(
        map((body): RunWeatherDay[] => (Array.isArray(body?.days) ? body.days : [])),
        catchError(() => of<RunWeatherDay[]>([])),
      ),
    { initialValue: [] },
  );
  protected readonly data = computed(() => {
    const state = this.state();
    return state.kind === 'loaded' ? state.data : null;
  });
  protected readonly rows = computed(() => {
    const data = this.data();
    return data ? calendarRows(data, this.weather()) : [];
  });
  protected readonly empty = computed(
    () =>
      this.data()?.weeks.every((week) => week.days.every((day) => day.runs.length === 0)) ?? false,
  );

  constructor() {
    // switchMap cancels the older request, so only the latest answer is shown.
    this.requests
      .pipe(
        switchMap((request) =>
          this.service.getCalendar(request.weeks).pipe(
            map((body) => ({ request, data: isCalendarResponse(body) ? body : null })),
            catchError(() => of({ request, data: null })),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe(({ request, data }) => this.apply(request, data));
    // After each finished sync, reload in place with the weeks already shown, or re-send a pending
    // "load older" so the click isn't lost. The first value is the initial 0.
    toObservable(this.sync.dataVersion)
      .pipe(skip(1), takeUntilDestroyed())
      .subscribe(() =>
        this.loadingMore()
          ? this.loadOlder()
          : this.requests.next({ weeks: this.loadedWeeks(), mode: 'quiet' }),
      );
  }

  ngOnInit(): void {
    this.load();
    this.sync.start();
  }

  protected load(): void {
    this.state.set({ kind: 'loading' });
    this.requests.next({ weeks: WEEKS_STEP, mode: 'visible' });
  }

  protected loadOlder(): void {
    this.loadingMore.set(true);
    this.moreFailed.set(false);
    this.requests.next({ weeks: this.loadedWeeks() + WEEKS_STEP, mode: 'more' });
  }

  private loadedWeeks(): number {
    const state = this.state();
    return state.kind === 'loaded' ? state.weeks : WEEKS_STEP;
  }

  private apply(request: CalendarRequest, data: CalendarResponse | null): void {
    this.loadingMore.set(false);
    if (data) {
      this.state.set({ kind: 'loaded', data, weeks: request.weeks });
    } else if (request.mode === 'more') {
      this.moreFailed.set(true);
    } else if (this.state().kind !== 'loaded') {
      // A failed quiet reload keeps the rows; one that replaced a visible load still ends the spinner.
      this.state.set({ kind: 'error' });
    }
  }
}
