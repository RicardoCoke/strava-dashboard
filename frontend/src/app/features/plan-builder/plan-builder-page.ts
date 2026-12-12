import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Subject, catchError, filter, map, merge, of, switchMap, timer } from 'rxjs';
import {
  DraftPace,
  DraftWeek,
  PlanPreviewRequest,
  PlanPreviewResponse,
  isPlanPreviewResponse,
} from '../../core/api/plan-builder.models';
import { PlanBuilderService } from '../../core/api/plan-builder.service';
import { TrainingPlanService } from '../../core/api/training-plan.service';
import { PersonStore } from '../../core/person/person.store';
import { formatShortDate } from '../../shared/format/dates';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { isTrainingPlanResponse } from '../calendar-like-build/plan-view';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { PaceTable } from './pace-table/pace-table';
import {
  DEFAULT_WEEKS,
  MAX_WEEKS,
  PREVIEW_DEBOUNCE_MS,
  copyPreviousWeek,
  emptyWeek,
  initialPaces,
  issueLocation,
  removedHaveEntries,
  resizeWeeks,
  startDateVariable,
  weekHasEntries,
  weekHeading,
} from './plan-draft';
import { WeekCard } from './week-card/week-card';

/** The answer to one request; `data` is null when it failed or had the wrong shape. */
interface PreviewResult {
  for: PlanPreviewRequest;
  data: PlanPreviewResponse | null;
}

/**
 * Builds a plan CSV from a race date and an AM/PM grid (feature 027). The backend works out every number
 * and the CSV on each change; this page only holds the draft and shows the latest answer.
 */
@Component({
  selector: 'app-plan-builder-page',
  imports: [NavMenu, PaceTable, PersonSwitch, RingSpinner, WeekCard, WeeklySummaryBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './plan-builder-page.html',
  styleUrl: './plan-builder-page.scss',
})
export class PlanBuilderPage {
  private readonly service = inject(PlanBuilderService);
  private readonly retries = new Subject<void>();

  protected readonly maxWeeks = MAX_WEEKS;
  protected readonly variable = startDateVariable(inject(PersonStore).person());
  protected readonly pacesReady = signal(false);
  protected readonly pacesUnavailable = signal(false);
  protected readonly weeksError = signal(false);
  protected readonly raceDate = signal('');
  protected readonly paces = signal<DraftPace[]>([]);
  protected readonly weeks = signal<DraftWeek[]>(Array.from({ length: DEFAULT_WEEKS }, emptyWeek));

  /** A new object on every change, so a preview can tell whether it answers the current draft. */
  private readonly request = computed<PlanPreviewRequest | null>(() =>
    this.pacesReady()
      ? { raceDate: this.raceDate(), paces: this.paces(), weeks: this.weeks() }
      : null,
  );
  private readonly result = signal<PreviewResult | null>(null);
  /** The last successful answer: its numbers stay on screen while the next one is on its way. */
  private readonly lastGood = signal<{ for: PlanPreviewRequest; data: PlanPreviewResponse } | null>(
    null,
  );
  private readonly lastData = computed(() => this.lastGood()?.data ?? null);

  private readonly current = computed(() => {
    const result = this.result();
    return result !== null && result.for === this.request() ? result : null;
  });
  protected readonly status = computed<'updating' | 'error' | 'issues' | 'ready'>(() => {
    const current = this.current();
    if (current === null) {
      return 'updating';
    }
    if (current.data === null) {
      return 'error';
    }
    return current.data.issues.length === 0 && current.data.csv !== null ? 'ready' : 'issues';
  });
  protected readonly issueItems = computed(() =>
    (this.current()?.data?.issues ?? []).map(
      (issue) => issueLocation(issue, this.weeks().length) + issue.message,
    ),
  );
  /** Only from an answer for this race date and week count: a stale date copied to .env shifts the plan. */
  protected readonly startDate = computed(() => {
    const last = this.lastGood();
    const matches =
      last !== null &&
      last.for.raceDate === this.raceDate() &&
      last.for.weeks.length === this.weeks().length;
    const start = matches ? last.data.startDate : null;
    return start === null ? null : { iso: start, label: formatShortDate(start) };
  });
  protected readonly paceIssues = computed(
    () => this.lastData()?.issues.filter((issue) => issue.pace !== null) ?? [],
  );
  /** The numbers are hidden while the last answer has a different number of weeks (AC14.3). */
  protected readonly weekViews = computed(() => {
    const data = this.lastData();
    const shown = data !== null && data.weeks.length === this.weeks().length ? data : null;
    return this.weeks().map((week, i) => ({
      week,
      preview: shown?.weeks[i] ?? null,
      issues: shown?.issues.filter((issue) => issue.week === i + 1) ?? [],
    }));
  });

  constructor() {
    inject(TrainingPlanService)
      .getTrainingPlan()
      .pipe(
        map((body: unknown) => (isTrainingPlanResponse(body) ? body.targetPaces : null)),
        catchError(() => of(null)),
        takeUntilDestroyed(),
      )
      .subscribe((targetPaces) => {
        this.pacesUnavailable.set(targetPaces === null);
        this.paces.set(initialPaces(targetPaces ?? []));
        this.pacesReady.set(true);
      });
    // switchMap cancels an older request, so only the latest draft's answer is kept. The debounce is a
    // switchMap to a timer, not debounceTime: that would send the pending draft when the page is destroyed.
    merge(
      toObservable(this.request).pipe(
        switchMap((request) => timer(PREVIEW_DEBOUNCE_MS).pipe(map(() => request))),
      ),
      this.retries.pipe(map(() => this.request())),
    )
      .pipe(
        filter((request): request is PlanPreviewRequest => request !== null),
        switchMap((request) =>
          this.service.preview(request).pipe(
            map((body): PreviewResult => ({
              for: request,
              data: isPlanPreviewResponse(body) ? body : null,
            })),
            catchError(() => of<PreviewResult>({ for: request, data: null })),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((result) => {
        this.result.set(result);
        if (result.data !== null) {
          this.lastGood.set({ for: result.for, data: result.data });
        }
      });
  }

  protected setRaceDate(event: Event): void {
    this.raceDate.set((event.target as HTMLInputElement).value);
  }

  /** On `change` only, so typing 18 over 16 never passes through 1 week (AC2.4). */
  protected setWeekCount(event: Event): void {
    const input = event.target as HTMLInputElement;
    const count = input.valueAsNumber;
    const valid = Number.isInteger(count) && count >= 1 && count <= MAX_WEEKS;
    this.weeksError.set(!valid);
    if (!valid) {
      return;
    }
    const weeks = this.weeks();
    const removed = weeks.length - count;
    const asked = removed > 0 && removedHaveEntries(weeks, count);
    const question =
      removed === 1
        ? 'Remove the first week and everything in it?'
        : `Remove the first ${removed} weeks and everything in them?`;
    if (asked && !window.confirm(question)) {
      input.value = String(weeks.length);
      return;
    }
    this.weeks.set(resizeWeeks(weeks, count));
  }

  protected setWeek(index: number, week: DraftWeek): void {
    this.weeks.update((weeks) => weeks.map((w, i) => (i === index ? week : w)));
  }

  protected copyPrevious(index: number): void {
    const weeks = this.weeks();
    const into = weekHeading(index, weeks.length);
    const from = weekHeading(index - 1, weeks.length);
    if (
      weekHasEntries(weeks[index]) &&
      !window.confirm(`Replace ${into} with a copy of ${from}?`)
    ) {
      return;
    }
    this.weeks.set(copyPreviousWeek(weeks, index));
  }

  protected retry(): void {
    this.result.set(null);
    this.retries.next();
  }

  /** Saves the CSV exactly as the backend wrote it; nothing is stored in the browser (AC11.2). */
  protected download(): void {
    const data = this.current()?.data;
    if (!data?.csv || !data.fileName) {
      return;
    }
    const url = URL.createObjectURL(new Blob([data.csv], { type: 'text/csv;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = data.fileName;
    link.click();
    URL.revokeObjectURL(url);
  }
}
