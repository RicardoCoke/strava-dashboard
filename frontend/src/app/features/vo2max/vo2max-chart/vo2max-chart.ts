import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { WeekVo2max } from '../../../core/api/vo2max.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, chartLabel, inSpan, noDataText } from '../../../shared/chart/graph-range';
import { VO2MAX_CHART_LABEL, buildVo2maxOptions } from '../vo2max.options';

@Component({
  selector: 'app-vo2max-chart',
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
export class Vo2maxChart {
  readonly weeks = input.required<WeekVo2max[]>();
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
  protected readonly label = computed(() => chartLabel(VO2MAX_CHART_LABEL, this.span()));
  protected readonly options = computed(() => buildVo2maxOptions(this.shown()));
}
