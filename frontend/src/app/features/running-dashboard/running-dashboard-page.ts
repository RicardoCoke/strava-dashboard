import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  Injector,
  OnInit,
  afterNextRender,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { skip } from 'rxjs';
import { RunningDashboardResponse } from '../../core/api/running-dashboard.models';
import { RunningDashboardService } from '../../core/api/running-dashboard.service';
import { SyncStore } from '../../core/sync/sync.store';
import { GRAPH_RANGES, GraphRange } from '../../shared/chart/graph-range';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { BuildCalendarSection } from '../calendar-like-build/build-calendar-section/build-calendar-section';
import { CalendarLikeBuild } from '../calendar-like-build/calendar-like-build';
import { TrainingPlanStore } from '../calendar-like-build/training-plan.store';
import { EfficiencyFactorSection } from '../efficiency-factor/efficiency-factor-section';
import { LongRunDriftSection } from '../long-run-drift/long-run-drift-section';
import { MarathonPaceSection } from '../marathon-pace/marathon-pace-section/marathon-pace-section';
import { RaceDayFormSection } from '../race-day-form/race-day-form-section';
import { RingsSection } from '../rings/rings-section';
import { TrainingLoadSection } from '../training-load/training-load-section';
import { Vo2maxSection } from '../vo2max/vo2max-section';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { WellnessSection } from '../wellness/wellness-section';
import { HeadlineTiles } from './headline-tiles/headline-tiles';
import { HeartRateTrendChart } from './heart-rate-trend-chart/heart-rate-trend-chart';
import { SyncBanner } from './sync-banner/sync-banner';
import { WeeklyDistanceChart } from './weekly-distance-chart/weekly-distance-chart';
import { WorkoutPaceComparisonChart } from './workout-pace-comparison-chart/workout-pace-comparison-chart';

type DashboardState =
  { kind: 'loading' } | { kind: 'error' } | { kind: 'loaded'; data: RunningDashboardResponse };

function hasNoRuns(data: RunningDashboardResponse): boolean {
  return (
    data.weeklyDistance.weeks.every((week) => week.runCount === 0) &&
    data.heartRateTrend.types.length === 0 &&
    data.workoutPaceComparison.types.length === 0
  );
}

@Component({
  selector: 'app-running-dashboard-page',
  imports: [
    CalendarLikeBuild,
    TrainingLoadSection,
    RaceDayFormSection,
    WellnessSection,
    RingsSection,
    NavMenu,
    PersonSwitch,
    WeeklySummaryBell,
    Vo2maxSection,
    MarathonPaceSection,
    BuildCalendarSection,
    RingSpinner,
    SyncBanner,
    HeadlineTiles,
    WeeklyDistanceChart,
    HeartRateTrendChart,
    LongRunDriftSection,
    EfficiencyFactorSection,
    WorkoutPaceComparisonChart,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [TrainingPlanStore, SyncStore],
  templateUrl: './running-dashboard-page.html',
  styleUrl: './running-dashboard-page.scss',
})
export class RunningDashboardPage implements OnInit {
  private readonly service = inject(RunningDashboardService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly injector = inject(Injector);
  protected readonly sync = inject(SyncStore);

  protected readonly state = signal<DashboardState>({ kind: 'loading' });
  /** Not stored: every new page starts on Default (028). */
  protected readonly range = signal<GraphRange>('default');
  /** The picked range first, so the others open to its right and Tab follows the screen order. */
  protected readonly ranges = computed(() => {
    const picked = this.range();
    return [
      ...GRAPH_RANGES.filter((option) => option.range === picked),
      ...GRAPH_RANGES.filter((option) => option.range !== picked),
    ];
  });
  protected readonly selectedHrTypeKey = signal<string | null>(null);
  protected readonly selectedPaceTypeKey = signal<string | null>(null);
  protected readonly data = computed(() => {
    const state = this.state();
    return state.kind === 'loaded' ? state.data : null;
  });
  protected readonly empty = computed(() => {
    const data = this.data();
    return data !== null && hasNoRuns(data);
  });

  constructor() {
    // After each finished sync, reload in place (feature 009, R9). The first value is the initial 0.
    toObservable(this.sync.dataVersion)
      .pipe(skip(1), takeUntilDestroyed())
      .subscribe(() => this.load({ quiet: true }));
  }

  ngOnInit(): void {
    this.load();
    this.sync.start();
  }

  protected retry(): void {
    this.load();
  }

  /** Moving the picked button to the front drops its focus, so a keyboard user gets it back. */
  protected pickRange(range: GraphRange, button: HTMLButtonElement): void {
    const hadFocus = document.activeElement === button;
    this.range.set(range);
    if (hadFocus) {
      afterNextRender(() => button.focus(), { injector: this.injector });
    }
  }

  /** A quiet reload keeps the current content while it runs and if it fails. */
  private load({ quiet } = { quiet: false }): void {
    if (!quiet) {
      this.state.set({ kind: 'loading' });
    }
    this.service
      .getDashboard()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => this.state.set({ kind: 'loaded', data }),
        error: () => {
          if (!quiet) {
            this.state.set({ kind: 'error' });
          }
        },
      });
  }
}
