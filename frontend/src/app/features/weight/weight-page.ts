import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Subject, catchError, map, of, skip, switchMap } from 'rxjs';
import { WeightRange, WeightResponse, isWeightResponse } from '../../core/api/weight.models';
import { WeightService } from '../../core/api/weight.service';
import { SyncStore } from '../../core/sync/sync.store';
import { ChartComponent } from '../../shared/chart/chart';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { buildWeightOptions, weightChartLabel } from './weight.options';
import { WEIGHT_RANGES, emptyText, isEmpty, weekRows } from './weight.view';

type WeightState =
  | { kind: 'loading' }
  | { kind: 'error' }
  | { kind: 'loaded'; data: WeightResponse; range: WeightRange };

/** Weigh-ins, trend and projection with weekly averages, over 1 week to 90 days (feature 032). */
@Component({
  selector: 'app-weight-page',
  imports: [ChartComponent, NavMenu, PersonSwitch, RingSpinner, WeeklySummaryBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [SyncStore],
  templateUrl: './weight-page.html',
  styleUrl: './weight-page.scss',
})
export class WeightPage implements OnInit {
  private readonly service = inject(WeightService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly sync = inject(SyncStore);
  private readonly loads = new Subject<WeightRange>();

  protected readonly ranges = WEIGHT_RANGES;
  protected readonly range = signal<WeightRange>(90);
  protected readonly state = signal<WeightState>({ kind: 'loading' });
  protected readonly view = computed(() => {
    const state = this.state();
    if (state.kind !== 'loaded') {
      return null;
    }
    const { days, weeks } = state.data;
    return {
      empty: isEmpty(days),
      emptyText: emptyText(state.range),
      options: buildWeightOptions(days),
      label: weightChartLabel(state.range),
      rows: weekRows(weeks),
      hasProjection: days.some((day) => day.bandLowerKg !== null),
      // An older backend sends no `withings`, which shows no notice.
      withings: state.data.withings ?? null,
    };
  });

  // Feature 034: the "Re-sync Withings" button.
  protected readonly syncing = signal(false);
  protected readonly syncFailed = signal(false);

  constructor() {
    // switchMap cancels the older request, so only the latest range's answer is shown.
    this.loads
      .pipe(
        switchMap((range) =>
          this.service.getWeight(range).pipe(
            map((data) => (isWeightResponse(data) ? { data, range } : null)),
            catchError(() => of(null)),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((loaded) => {
        if (loaded) {
          this.state.set({ kind: 'loaded', ...loaded });
        } else if (this.state().kind !== 'loaded') {
          // A failed quiet reload keeps the content; one that replaced a visible load still ends the spinner.
          this.state.set({ kind: 'error' });
        }
      });
    // After each finished sync, reload in place (feature 009, R9). The first value is the initial 0.
    toObservable(this.sync.dataVersion)
      .pipe(skip(1), takeUntilDestroyed())
      .subscribe(() => this.loads.next(this.range()));
  }

  ngOnInit(): void {
    this.load();
    this.sync.start();
  }

  protected select(range: WeightRange): void {
    this.range.set(range);
    this.load();
  }

  protected load(): void {
    this.syncFailed.set(false);
    this.state.set({ kind: 'loading' });
    this.loads.next(this.range());
  }

  /** A 409 means Withings isn't connected any more: the reload shows the disconnected notice instead of an error. */
  protected resync(): void {
    this.syncing.set(true);
    this.syncFailed.set(false);
    const done = () => {
      this.syncing.set(false);
      this.loads.next(this.range());
    };
    this.service
      .syncWithings()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: done,
        error: (error: unknown) => {
          if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Conflict) {
            done();
          } else {
            this.syncing.set(false);
            this.syncFailed.set(true);
          }
        },
      });
  }
}
