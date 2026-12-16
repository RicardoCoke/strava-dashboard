import { ChangeDetectionStrategy, Component, computed, effect, input, output } from '@angular/core';
import type { ECharts, EChartsCoreOption } from 'echarts/core';
import { NgxEchartsDirective } from 'ngx-echarts';
import { withTouchZoom } from './touch-zoom';

/** The visible part of the x axis, in percent. */
export interface ZoomWindow {
  start: number;
  end: number;
}

/** The single wrapper around ngx-echarts; every chart in the app renders through it. */
@Component({
  selector: 'app-chart',
  imports: [NgxEchartsDirective],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div
    echarts
    class="chart"
    role="img"
    [attr.aria-label]="label()"
    [style.height.px]="height()"
    [options]="chartOptions()"
    (chartInit)="onInit($event)"
    (chartDataZoom)="onDataZoom($event)"
  ></div>`,
  styles: `
    .chart {
      width: 100%;
    }
  `,
})
export class ChartComponent {
  readonly options = input.required<EChartsCoreOption>();
  readonly label = input.required<string>();
  readonly height = input(300);
  readonly zoomChange = output<ZoomWindow>();
  /** The x value under the pointer; null once it leaves the graphs. */
  readonly cursorChange = output<number | null>();

  // `?.`: jsdom (tests) has no matchMedia.
  private readonly touch = globalThis.matchMedia?.('(pointer: coarse)').matches ?? false;
  protected readonly chartOptions = computed(() => withTouchZoom(this.options(), this.touch));
  private chart: ECharts | null = null;

  constructor() {
    // ngx-echarts sees a new size only some time later, and until then new options are drawn at the old one.
    effect(() => {
      const height = this.height();
      this.chart?.resize({ height });
    });
  }

  /** The scroll bar sends the window itself, a pinch sends it in a batch. */
  protected onDataZoom(event: ZoomWindow | { batch: ZoomWindow[] }): void {
    const { start, end } = 'batch' in event ? event.batch[0] : event;
    this.zoomChange.emit({ start, end });
  }

  protected onInit(chart: ECharts): void {
    this.chart = chart;
    // ngx-echarts has no output for this event.
    chart.on('updateAxisPointer', (event) => {
      const { axesInfo } = event as { axesInfo?: { value: number }[] };
      this.cursorChange.emit(axesInfo?.[0]?.value ?? null);
    });
  }
}
