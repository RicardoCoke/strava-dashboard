import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  computed,
  inject,
  linkedSignal,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, Subject, catchError, map, of, switchMap } from 'rxjs';
import {
  CompareFilter,
  CompareRunItem,
  WorkoutCompareResponse,
  isCompareRunsResponse,
  isWorkoutCompareResponse,
} from '../../core/api/workout-compare.models';
import { WorkoutCompareService } from '../../core/api/workout-compare.service';
import { sectionLoader } from '../../core/sync/section-loader';
import { SyncStore } from '../../core/sync/sync.store';
import { ZoomWindow } from '../../shared/chart/chart';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { CompareGraphs, CompareView } from './compare-graphs/compare-graphs';
import { CompareAxis, CompareZoom, ShownRuns } from './workout-compare.options';
import {
  DRIFT_FOOTNOTE,
  PIECES_CAVEAT,
  TABLE_METRICS,
  coarseNote,
  emptyListText,
  hasNoPoints,
  listRowText,
  missingPointsNote,
  promptText,
  runLabels,
  showAllText,
  showDriftFootnote,
  statsHeaders,
  statsRows,
  tableHeaders,
  tableNote,
  tableRows,
  tableTitle,
  viewNote,
} from './workout-compare.view';
import { ZoneTable } from './zone-table/zone-table';

type ListState =
  { kind: 'loading' } | { kind: 'error' } | { kind: 'loaded'; runs: CompareRunItem[] };

type CompareState =
  | { kind: 'idle' }
  | { kind: 'loading' }
  | { kind: 'error' }
  | { kind: 'loaded'; data: WorkoutCompareResponse };

const FILTERS: { value: CompareFilter; label: string }[] = [
  { value: 'all', label: 'All' },
  { value: 'workouts', label: 'Workouts' },
  { value: 'long', label: 'Long' },
  { value: 'easy', label: 'Easy' },
];

const MAX_SELECTED = 2;
const ZOOMS: CompareZoom[] = [1, 2, 4];

/** Two of the person's runs side by side: stacked graphs, stats, reps and time in zones (features 025 and 035). */
@Component({
  selector: 'app-workout-compare-page',
  imports: [CompareGraphs, NavMenu, PersonSwitch, RingSpinner, WeeklySummaryBell, ZoneTable],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [SyncStore],
  templateUrl: './workout-compare-page.html',
  styleUrls: ['./workout-compare-page.scss', './compare-table.scss'],
})
export class WorkoutComparePage implements OnInit {
  private readonly service = inject(WorkoutCompareService);
  private readonly sync = inject(SyncStore);
  private readonly compareLoads = new Subject<[number, number] | null>();

  protected readonly filters = FILTERS;
  protected readonly piecesCaveat = PIECES_CAVEAT;
  protected readonly driftFootnote = DRIFT_FOOTNOTE;
  protected readonly filter = signal<CompareFilter>('all');
  protected readonly list = signal<ListState>({ kind: 'loading' });
  protected readonly selected = signal<number[]>([]);
  protected readonly compare = signal<CompareState>({ kind: 'idle' });
  private readonly data = computed(() => {
    const state = this.compare();
    return state.kind === 'loaded' ? state.data : null;
  });
  // Chosen again for every new pair: two interval workouts open on their reps, by time so that equal reps end together.
  protected readonly chartView = linkedSignal<CompareView>(() =>
    this.data()?.intervals ? 'intervals' : 'whole',
  );
  protected readonly axis = linkedSignal<CompareAxis>(() =>
    this.data()?.intervals ? 'time' : 'distance',
  );
  protected readonly shown = linkedSignal<unknown, ShownRuns>({
    source: this.data,
    computation: () => [true, true],
  });
  /** The columns of the tables: 0 for the earlier run, 1 for the later one. */
  protected readonly columns = computed(() => [0, 1].filter((run) => this.shown()[run]));
  protected readonly zooms = ZOOMS;
  protected readonly zoom = signal<CompareZoom>(1);
  protected readonly metrics = TABLE_METRICS;
  /** The Reps table's metric, as an index into TABLE_METRICS. */
  protected readonly metric = signal(0);
  /** A card per row with every metric, instead of the one-metric table. */
  protected readonly showAllRows = signal(false);
  /** Anything that changes the x axis goes back to its left edge; collapsing a graph or switching a run doesn't. */
  protected readonly zoomWindow = linkedSignal<unknown, ZoomWindow>({
    source: () => [this.data(), this.chartView(), this.axis(), this.zoom()],
    computation: () => ({ start: 0, end: 100 / this.zoom() }),
  });

  protected readonly emptyText = computed(() => emptyListText(this.filter()));
  protected readonly prompt = computed(() => promptText(this.selected().length));
  protected readonly rows = computed(() => {
    const list = this.list();
    const selected = this.selected();
    return list.kind !== 'loaded'
      ? []
      : list.runs.map((run) => ({
          id: run.id,
          text: listRowText(run),
          name: run.name,
          treadmill: run.treadmill,
          checked: selected.includes(run.id),
        }));
  });
  protected readonly view = computed(() => {
    const data = this.data();
    return data === null
      ? null
      : {
          data,
          labels: runLabels(data),
          coarse: coarseNote(data),
          viewNote: viewNote(data),
          noPoints: hasNoPoints(data),
          missing: missingPointsNote(data),
          statsHeaders: statsHeaders(data),
          stats: statsRows(data),
          driftFootnote: showDriftFootnote(data),
          tableTitle: tableTitle(data),
          tableNote: tableNote(data),
          showAllText: showAllText(data),
          tableHeaders: tableHeaders(data),
          tableRows: tableRows(data),
        };
  });

  protected readonly loadList = sectionLoader<ListState>(this.list, {
    fetch: () => this.service.getRuns(this.filter()),
    loaded: (body) => (isCompareRunsResponse(body) ? { kind: 'loaded', runs: body.runs } : null),
  });

  constructor() {
    // Not a sectionLoader: a sync must not reload the comparison, which would reset its chart. switchMap cancels the
    // older request, so only the latest pair's answer is shown.
    this.compareLoads
      .pipe(
        switchMap((pair) =>
          pair === null
            ? EMPTY
            : this.service.compare(...pair).pipe(
                map((data) => (isWorkoutCompareResponse(data) ? data : null)),
                catchError(() => of(null)),
              ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((data) => this.compare.set(data ? { kind: 'loaded', data } : { kind: 'error' }));
  }

  ngOnInit(): void {
    this.loadList();
    this.sync.start();
  }

  protected selectFilter(filter: CompareFilter): void {
    this.filter.set(filter);
    this.select([]);
    this.loadList();
  }

  /** A third pick replaces the one picked first. */
  protected toggle(id: number, checked: boolean): void {
    const without = this.selected().filter((selected) => selected !== id);
    this.select(checked ? [...without, id].slice(-MAX_SELECTED) : without);
  }

  protected loadComparison(): void {
    const [a, b] = this.selected();
    this.compare.set({ kind: 'loading' });
    this.compareLoads.next([a, b]);
  }

  protected pickMetric(metric: number): void {
    this.metric.set(metric);
    this.showAllRows.set(false);
  }

  protected toggleRun(run: number): void {
    const [earlier, later] = this.shown();
    this.shown.set(run === 0 ? [!earlier, later] : [earlier, !later]);
  }

  private select(ids: number[]): void {
    this.selected.set(ids);
    if (ids.length === MAX_SELECTED) {
      this.loadComparison();
    } else {
      this.compare.set({ kind: 'idle' });
      this.compareLoads.next(null);
    }
  }
}
