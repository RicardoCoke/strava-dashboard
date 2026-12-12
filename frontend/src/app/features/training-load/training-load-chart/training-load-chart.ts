import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TrainingLoadResponse } from '../../../core/api/training-load.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { DateSpan, chartLabel, inSpan } from '../../../shared/chart/graph-range';
import { TRAINING_LOAD_CHART_LABEL, buildTrainingLoadOptions } from '../training-load.options';

/** Never empty on a graph range: the backend sends one entry per day. */
@Component({
  selector: 'app-training-load-chart',
  imports: [ChartComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<app-chart [options]="options()" [label]="label()" />`,
})
export class TrainingLoadChart {
  readonly load = input.required<TrainingLoadResponse>();
  /** The dashboard's graph range (028); null on Default. */
  readonly span = input<DateSpan | null>(null);

  protected readonly label = computed(() => chartLabel(TRAINING_LOAD_CHART_LABEL, this.span()));
  protected readonly options = computed(() => {
    const load = this.load();
    return buildTrainingLoadOptions({
      ...load,
      days: inSpan(load.days, this.span(), (day) => day.date),
    });
  });
}
