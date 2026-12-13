import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { WeeklyDistance } from '../../../core/api/running-dashboard.models';
import { ChartComponent } from '../../../shared/chart/chart';
import {
  GraphRange,
  chartLabel,
  inSpan,
  noDataText,
  rangeSpan,
} from '../../../shared/chart/graph-range';
import { buildWeeklyDistanceOptions } from '../chart-options/weekly-distance.options';

/** The backend sends 14 weeks so 90 days fits (028); Default shows the 9 it always has. */
const DEFAULT_WEEK_COUNT = 9;
const DEFAULT_LABEL = 'Running kilometres per week, last 9 weeks';

@Component({
  selector: 'app-weekly-distance-chart',
  imports: [ChartComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card">
      <h2>Weekly distance</h2>
      @if (hasRuns()) {
        <app-chart [options]="options()" [label]="label()" />
        <p class="note">{{ zonesNote() }}</p>
      } @else if (span(); as span) {
        <p class="empty">{{ noDataText(span) }}</p>
      } @else {
        <p class="empty">No runs in the last 9 weeks</p>
      }
    </section>
  `,
})
export class WeeklyDistanceChart {
  readonly weekly = input.required<WeeklyDistance>();
  /** The backend's today, for the graph range. */
  readonly today = input.required<string>();
  readonly range = input<GraphRange>('default');

  protected readonly noDataText = noDataText;
  protected readonly span = computed(() => rangeSpan(this.range(), this.today()));
  /** Whole weeks overlapping the span, so a week is never cut short. */
  private readonly weeks = computed(() => {
    const weeks = this.weekly().weeks;
    const span = this.span();
    return span ? inSpan(weeks, span, (week) => week.weekEnd) : weeks.slice(-DEFAULT_WEEK_COUNT);
  });
  protected readonly hasRuns = computed(() => this.weeks().some((week) => week.runCount > 0));
  protected readonly label = computed(() => chartLabel(DEFAULT_LABEL, this.span()));
  protected readonly options = computed(() => buildWeeklyDistanceOptions(this.weeks()));
  /** The Training load card's zones text, also the only zone info screen readers get (030). */
  protected readonly zonesNote = computed(
    () =>
      this.weekly().zones?.label ?? 'Set LTHR_BPM in .env to colour the bars by heart-rate zone.',
  );
}
