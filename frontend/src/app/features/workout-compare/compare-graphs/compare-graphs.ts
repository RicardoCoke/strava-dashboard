import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
  linkedSignal,
  model,
  signal,
  untracked,
} from '@angular/core';
import { WorkoutCompareResponse } from '../../../core/api/workout-compare.models';
import { ChartComponent, ZoomWindow } from '../../../shared/chart/chart';
import { readCollapsedGraphs, writeCollapsedGraphs } from '../collapsed-graphs';
import {
  CompareAxis,
  CompareZoom,
  LABEL_HEIGHT,
  METRICS,
  MetricKey,
  PLOT_LEFT,
  PLOT_RIGHT,
  ShownRuns,
  buildCompareOptions,
  compareChartLabel,
  graphLayout,
  lapSpan,
  pairedSpans,
  valueAt,
  xMax,
} from '../workout-compare.options';
import { lapText, lapTitle, runLabels } from '../workout-compare.view';

export type CompareView = 'whole' | 'intervals';

const PERCENT = 100;

/**
 * A lap strip per run above pace, power, heart rate and cadence graphs on one x axis (feature 035). The label rows
 * lie on top of the chart, at the places the layout leaves free, and show both runs' values at the cursor.
 */
@Component({
  selector: 'app-compare-graphs',
  imports: [ChartComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './compare-graphs.html',
  styleUrl: './compare-graphs.scss',
})
export class CompareGraphs {
  readonly data = input.required<WorkoutCompareResponse>();
  readonly view = input.required<CompareView>();
  readonly axis = input.required<CompareAxis>();
  readonly zoom = input.required<CompareZoom>();
  readonly shown = input.required<ShownRuns>();
  /** Kept by the page, so it survives switching both runs off, which removes the graphs. */
  readonly window = model.required<ZoomWindow>();

  protected readonly labelHeight = LABEL_HEIGHT;
  protected readonly plotLeft = PLOT_LEFT;
  protected readonly plotRight = PLOT_RIGHT;

  private readonly collapsed = signal(readCollapsedGraphs());
  private readonly cursor = linkedSignal<unknown, number | null>({
    source: () => [this.data(), this.view(), this.axis(), this.zoom()],
    computation: () => null,
  });

  private readonly charts = computed(() => {
    const data = this.data();
    return this.view() === 'intervals' && data.intervals ? data.intervals : data.runs;
  });

  /** Per metric that either run has: which of the two runs has it. */
  private readonly metrics = computed(() =>
    METRICS.map((metric) => ({
      metric,
      hasData: this.data().runs.map((run) => run.points.some((p) => metric.value(p) !== null)),
    })).filter(({ hasData }) => hasData.some(Boolean)),
  );

  protected readonly layout = computed(() =>
    graphLayout(
      this.metrics().map(({ metric }) => metric),
      this.collapsed(),
      this.zoom(),
    ),
  );
  private readonly openMetrics = computed(() =>
    this.layout()
      .rows.filter((row) => row.open)
      .map((row) => row.metric),
  );
  protected readonly label = computed(() =>
    compareChartLabel(this.openMetrics(), this.axis(), this.view() === 'intervals'),
  );
  /** Null when every graph is collapsed. */
  protected readonly options = computed(() =>
    this.openMetrics().length === 0
      ? null
      : buildCompareOptions({
          charts: this.charts(),
          shown: this.shown(),
          layout: this.layout(),
          axis: this.axis(),
          zoom: this.zoom(),
          symbols: this.data().resolution === 'splits',
          // The chart moves its own window; rebuilding it for that would stop a pinch or scroll halfway.
          window: untracked(this.window),
        }),
  );

  protected readonly rows = computed(() => {
    const labels = runLabels(this.data());
    const runs = ([0, 1] as const).filter((run) => this.shown()[run]);
    return this.layout().rows.map(({ metric, open, labelTop }, i) => ({
      key: metric.key,
      name: metric.name,
      unit: metric.unit,
      open,
      top: labelTop,
      values: runs.map((run) => {
        const value = valueAt(this.charts()[run].points, metric, this.axis(), this.cursor());
        const hasData = this.metrics()[i].hasData[run];
        return {
          run,
          label: labels[run],
          text: !hasData ? 'no data' : value === null ? '—' : metric.text(value),
        };
      }),
    }));
  });

  protected readonly strips = computed(() => {
    const labels = runLabels(this.data());
    const charts = this.charts();
    const intervals = this.view() === 'intervals';
    const spans = charts.map((chart) => chart.laps.map((lap) => lapSpan(lap, this.axis())));
    return ([0, 1] as const)
      .filter((run) => this.shown()[run] && charts[run].laps.length > 0)
      .map((run) => {
        // Both strips end together: intervals pair each rep's cards, the whole run gives each strip its own scale.
        const own = intervals ? pairedSpans(spans[run], spans[1 - run]) : spans[run];
        const max = xMax(intervals ? charts : [charts[run]], this.axis());
        return {
          run,
          label: labels[run],
          blocks: own.map(([start, end], i) => ({
            left: (start / max) * PERCENT,
            width: ((end - start) / max) * PERCENT,
            text: lapText(charts[run].laps[i]),
            title: lapTitle(charts[run].laps[i], this.data().zones),
          })),
        };
      });
  });
  /** The strips are as wide as the whole x axis and shifted, so they show the same part of it as the graphs. */
  protected readonly stripFrame = computed(() => {
    const { start, end } = this.window();
    const width = PERCENT / (end - start);
    return { left: -start * width, width: PERCENT * width };
  });

  protected toggle(key: MetricKey): void {
    const collapsed = this.collapsed();
    this.collapsed.set(
      collapsed.includes(key) ? collapsed.filter((other) => other !== key) : [...collapsed, key],
    );
    writeCollapsedGraphs(this.collapsed());
  }

  protected onCursor(x: number | null): void {
    this.cursor.set(x);
  }
}
