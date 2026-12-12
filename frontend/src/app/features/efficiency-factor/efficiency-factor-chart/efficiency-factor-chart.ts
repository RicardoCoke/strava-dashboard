import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { EfPoint } from '../../../core/api/efficiency-factor.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, inSpan, noDataText } from '../../../shared/chart/graph-range';
import {
  EFFICIENCY_FACTOR_CHART_LABEL,
  buildEfficiencyFactorOptions,
} from '../efficiency-factor.options';

@Component({
  selector: 'app-efficiency-factor-chart',
  imports: [ChartComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (rangeEmpty(); as text) {
      <p class="empty">{{ text }}</p>
    } @else {
      <app-chart [options]="options()" [label]="label" />
    }
  `,
})
export class EfficiencyFactorChart {
  readonly points = input.required<EfPoint[]>();
  /** The dashboard's graph range (028); null on Default. */
  readonly span = input<DateSpan | null>(null);

  private readonly shown = computed(() =>
    inSpan(this.points(), this.span(), (point) => point.date),
  );
  protected readonly rangeEmpty = computed(() => {
    const span = this.span();
    return span && this.shown().length === 0 ? noDataText(span) : null;
  });
  protected readonly label = EFFICIENCY_FACTOR_CHART_LABEL;
  protected readonly options = computed(() =>
    buildEfficiencyFactorOptions(this.shown(), this.span()),
  );
}
