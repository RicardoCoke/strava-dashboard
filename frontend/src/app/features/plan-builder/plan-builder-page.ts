import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Subject, catchError, filter, map, merge, of, switchMap, timer } from 'rxjs';
import {
  DraftPace,
  DraftWeek,
  PlanIssue,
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
  RACE_WEEK,
  TYPICAL_WEEK,
  WeekOverrides,
  copyPreviousWeek,
  emptyWeek,
  fillWeeks,
  initialPaces,
  issueLocation,
  removedHaveChanges,
  resizeOverrides,
  startDateVariable,
  typicalIssues,
  weekHeading,
} from './plan-draft';
import { WeekCard } from './week-card/week-card';

/** The answer to one request; `data` is null when it failed or had the wrong shape. */
interface PreviewResult {
  for: PlanPreviewRequest;
  data: PlanPreviewResponse | null;
}

/**
 * Builds a plan CSV from a race date and an AM/PM grid (feature 027): one typical week that every week before
 * race week follows unless changed on its own (029). The backend works out every number and the CSV on each
 * change; this page only holds the draft and shows the latest answer.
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
  protected readonly typicalHeading = TYPICAL_WEEK;
  protected readonly raceHeading = RACE_WEEK;
  protected readonly variable = startDateVariable(inject(PersonStore).person());
  protected readonly pacesReady = signal(false);
  protected readonly pacesUnavailable = signal(false);
  protected readonly weeksError = signal(false);
  protected readonly raceDate = signal('');
  protected readonly paces = signal<DraftPace[]>([]);
  protected readonly typical = signal<DraftWeek>(emptyWeek());
  protected readonly overrides = signal<WeekOverrides>(
    Array.from({ length: DEFAULT_WEEKS - 1 }, () => null),
  );
  protected readonly raceWeek = signal<DraftWeek>(emptyWeek());
  protected readonly singleWeeksOpen = signal(false);
  protected readonly weekCount = computed(() => this.overrides().length + 1);

  /** Unchanged while the same week objects are sent: a typical-week edit no week follows sends nothing. */
  private readonly weeks = computed(
    () => fillWeeks(this.typical(), this.overrides(), this.raceWeek()),
    { equal: (a, b) => a.length === b.length && a.every((week, i) => week === b[i]) },
  );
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
  /** An issue repeated by every week that follows the typical week is listed once (029 AC7.4). */
  protected readonly issueItems = computed(() => [
    ...new Set(
      (this.current()?.data?.issues ?? []).map(
        (issue) => issueLocation(issue, this.overrides()) + issue.message,
      ),
    ),
  ]);
  /** Only from an answer for this race date and week count: a stale date copied to .env shifts the plan. */
  protected readonly startDate = computed(() => {
    const last = this.lastGood();
    const matches =
      last !== null &&
      last.for.raceDate === this.raceDate() &&
      last.for.weeks.length === this.weekCount();
    const start = matches ? last.data.startDate : null;
    return start === null ? null : { iso: start, label: formatShortDate(start) };
  });
  protected readonly paceIssues = computed(
    () => this.lastData()?.issues.filter((issue) => issue.pace !== null) ?? [],
  );
  /** The last answer, hidden while it has a different number of weeks (027 AC14.3). */
  private readonly shown = computed(() => {
    const data = this.lastData();
    return data !== null && data.weeks.length === this.weekCount() ? data : null;
  });
  /** The numbers of the first week that follows the typical week, if any does (029 AC2.5). */
  protected readonly typicalView = computed(() => {
    const first = this.overrides().indexOf(null);
    return {
      preview: first === -1 ? null : (this.shown()?.weeks[first] ?? null),
      issues: typicalIssues(this.shown()?.issues ?? [], this.overrides()),
    };
  });
  /** Week 1 … N-1; weeks that follow the typical week show its entries and no issues (029 AC4.3, AC7.2). */
  protected readonly singleWeekViews = computed(() =>
    this.overrides().map((own, i) => ({
      heading: weekHeading(i, this.weekCount()),
      copyFrom: i === 0 ? null : weekHeading(i - 1, this.weekCount()),
      week: own ?? this.typical(),
      changed: own !== null,
      preview: this.shown()?.weeks[i] ?? null,
      issues: own === null ? [] : this.weekIssues(i),
    })),
  );
  protected readonly raceView = computed(() => ({
    preview: this.shown()?.weeks[this.weekCount() - 1] ?? null,
    issues: this.weekIssues(this.weekCount() - 1),
  }));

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
    const overrides = this.overrides();
    const removed = this.weekCount() - count;
    const asked = removed > 0 && removedHaveChanges(overrides, count);
    const question =
      removed === 1
        ? 'Remove the first week and everything in it?'
        : `Remove the first ${removed} weeks and everything in them?`;
    if (asked && !window.confirm(question)) {
      input.value = String(this.weekCount());
      return;
    }
    this.overrides.set(resizeOverrides(overrides, count));
  }

  /** Any edit to a single week makes it Changed, even one that matches the typical week (029 AC5.2). */
  protected setSingleWeek(index: number, week: DraftWeek | null): void {
    this.overrides.update((overrides) => overrides.map((own, i) => (i === index ? week : own)));
  }

  protected backToTypical(index: number): void {
    const heading = weekHeading(index, this.weekCount());
    if (window.confirm(`Put ${heading} back to the typical week?`)) {
      this.setSingleWeek(index, null);
    }
  }

  protected copyPrevious(index: number): void {
    const into = weekHeading(index, this.weekCount());
    const from = weekHeading(index - 1, this.weekCount());
    if (
      this.overrides()[index] !== null &&
      !window.confirm(`Replace ${into} with a copy of ${from}?`)
    ) {
      return;
    }
    this.overrides.set(copyPreviousWeek(this.overrides(), this.typical(), index));
  }

  private weekIssues(index: number): PlanIssue[] {
    return this.shown()?.issues.filter((issue) => issue.week === index + 1) ?? [];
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
