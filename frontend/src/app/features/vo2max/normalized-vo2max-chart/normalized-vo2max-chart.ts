import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { NormalizedWeekVo2max } from '../../../core/api/normalized-vo2max.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, chartLabel, inSpan, noDataText } from '../../../shared/chart/graph-range';
import {
  NORMALIZED_VO2MAX_CHART_LABEL,
  buildNormalizedVo2maxOptions,
} from '../normalized-vo2max.options';

@Component({
  selector: 'app-normalized-vo2max-chart',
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
export class NormalizedVo2maxChart {
  readonly weeks = input.required<NormalizedWeekVo2max[]>();
  /** The dashboard's graph range (028); null on Default. */
  readonly span = input<DateSpan | null>(null);

  /** Whole weeks overlapping the span. */
  private readonly shown = computed(() =>
    inSpan(this.weeks(), this.span(), (week) => week.weekEnd),
  );
  protected readonly rangeEmpty = computed(() => {
    const span = this.span();
    return span && this.shown().every((week) => week.vo2max === null) ? noDataText(span) : null;
  });
  protected readonly label = computed(() => chartLabel(NORMALIZED_VO2MAX_CHART_LABEL, this.span()));
  protected readonly options = computed(() => buildNormalizedVo2maxOptions(this.shown()));
}
