import { Directive, input, output } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ChartComponent, ZoomWindow } from './chart';

/** ECharts can't render in jsdom, so this stands in for the ngx-echarts directive. */
// eslint-disable-next-line @angular-eslint/directive-selector -- it has to match the same attribute
@Directive({ selector: '[echarts]' })
class EchartsStub {
  readonly options = input<object>();
  readonly chartInit = output<object>();
  readonly chartDataZoom = output<object>();
}

describe('ChartComponent', () => {
  function render() {
    TestBed.overrideComponent(ChartComponent, { set: { imports: [EchartsStub] } });
    const fixture = TestBed.createComponent(ChartComponent);
    fixture.componentRef.setInput('options', {});
    fixture.componentRef.setInput('label', 'Invented chart');
    fixture.detectChanges();
    const debug = fixture.debugElement.query(By.directive(EchartsStub));
    return {
      fixture,
      chart: fixture.componentInstance,
      echarts: debug.injector.get(EchartsStub),
      element: debug.nativeElement as HTMLElement,
    };
  }

  it('035 R5 - is 300 px high unless told otherwise', () => {
    const { fixture, echarts, element } = render();
    const resize = vi.fn();
    echarts.chartInit.emit({ on: () => undefined, resize });
    expect(element.style.height).toBe('300px');
    fixture.componentRef.setInput('height', 580);
    fixture.detectChanges();
    expect(element.style.height).toBe('580px');
    expect(resize).toHaveBeenCalledWith({ height: 580 });
  });

  it('035 R18 - sends the visible window after a scroll and after a pinch', () => {
    const { chart, echarts } = render();
    const windows: ZoomWindow[] = [];
    chart.zoomChange.subscribe((window) => windows.push(window));

    echarts.chartDataZoom.emit({ type: 'datazoom', start: 25, end: 50 });
    echarts.chartDataZoom.emit({ type: 'datazoom', batch: [{ start: 10, end: 40 }] });

    expect(windows).toEqual([
      { start: 25, end: 50 },
      { start: 10, end: 40 },
    ]);
  });

  it('035 R4 - sends the x value under the pointer, and null when it leaves', () => {
    const { chart, echarts } = render();
    const cursors: (number | null)[] = [];
    chart.cursorChange.subscribe((x) => cursors.push(x));
    let handler: (event: object) => void = () => undefined;
    echarts.chartInit.emit({
      on: (name: string, listener: (event: object) => void) => {
        expect(name).toBe('updateAxisPointer');
        handler = listener;
      },
    });

    handler({ axesInfo: [{ axisDim: 'x', axisIndex: 0, value: 2.4 }] });
    handler({ axesInfo: [] });

    expect(cursors).toEqual([2.4, null]);
  });
});
