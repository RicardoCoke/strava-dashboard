import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { DriftPoint, DriftThresholds } from '../../../core/api/long-run-drift.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, chartLabel, inSpan, noDataText } from '../../../shared/chart/graph-range';
import { LONG_RUN_DRIFT_CHART_LABEL, buildLongRunDriftOptions } from '../long-run-drift.options';

@Component({
  selector: 'app-long-run-drift-chart',
  imports: [ChartComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (rangeEmpty(); as text) {
      <p class="empty">{{ text }}</p>
    } @else {
      <app-chart [options]="options()" [label]="label()" />
    }
  `,
})
export class LongRunDriftChart {
  readonly points = input.required<DriftPoint[]>();
  readonly thresholds = input.required<DriftThresholds>();
  /** The dashboard's graph range (028); null on Default. */
  readonly span = input<DateSpan | null>(null);

  private readonly shown = computed(() =>
    inSpan(this.points(), this.span(), (point) => point.date),
  );
  protected readonly rangeEmpty = computed(() => {
    const span = this.span();
    return span && this.shown().length === 0 ? noDataText(span) : null;
  });
  protected readonly label = computed(() => chartLabel(LONG_RUN_DRIFT_CHART_LABEL, this.span()));
  protected readonly options = computed(() =>
    buildLongRunDriftOptions(this.shown(), this.thresholds(), this.span()),
  );
}
