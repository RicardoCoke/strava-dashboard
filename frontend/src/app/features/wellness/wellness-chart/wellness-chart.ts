import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { WellnessResponse } from '../../../core/api/wellness.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, chartLabel, inSpan, noDataText } from '../../../shared/chart/graph-range';
import { WELLNESS_CHART_LABEL, buildWellnessOptions } from '../wellness.options';

/** The backend sends 90 days so 90d fits (028); Default shows the 84 it always has. */
const DEFAULT_DAYS = 84;

@Component({
  selector: 'app-wellness-chart',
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
export class WellnessChart {
  readonly wellness = input.required<WellnessResponse>();
  /** The dashboard's graph range (028); null on Default. */
  readonly span = input<DateSpan | null>(null);

  private readonly days = computed(() => {
    const days = this.wellness().days;
    const span = this.span();
    return span ? inSpan(days, span, (day) => day.date) : days.slice(-DEFAULT_DAYS);
  });
  protected readonly rangeEmpty = computed(() => {
    const span = this.span();
    const noReadings = this.days().every((day) => day.restingHrBpm === null && day.hrvMs === null);
    return span && noReadings ? noDataText(span) : null;
  });
  protected readonly label = computed(() => chartLabel(WELLNESS_CHART_LABEL, this.span()));
  protected readonly options = computed(() =>
    buildWellnessOptions({ ...this.wellness(), days: this.days() }),
  );
}
