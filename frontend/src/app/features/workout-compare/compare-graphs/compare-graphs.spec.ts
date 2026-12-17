import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { WorkoutCompareResponse } from '../../../core/api/workout-compare.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { stubCharts } from '../../../testing/dashboard-fixtures';
import {
  comparison,
  kmComparison,
  lap,
  withoutPower,
} from '../../../testing/workout-compare-fixtures';
import { CompareGraphs } from './compare-graphs';

const KEY = 'sd.compare.collapsedGraphs';

describe('CompareGraphs (035)', () => {
  let fixture: ComponentFixture<CompareGraphs>;

  beforeEach(() => {
    localStorage.clear();
    stubCharts();
  });
  afterEach(() => localStorage.clear());

  function render(data: WorkoutCompareResponse = comparison(), inputs: object = {}): void {
    fixture = TestBed.createComponent(CompareGraphs);
    set({
      data,
      view: 'whole',
      axis: 'distance',
      zoom: 1,
      shown: [true, true],
      window: { start: 0, end: 100 },
      ...inputs,
    });
  }
  function set(inputs: object): void {
    Object.entries(inputs).forEach(([name, value]) =>
      fixture.componentRef.setInput(name, value as unknown),
    );
    fixture.detectChanges();
  }

  const el = () => fixture.nativeElement as HTMLElement;
  const all = (selector: string) => Array.from(el().querySelectorAll<HTMLElement>(selector));
  const text = (node: Element) => node.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const chart = () =>
    fixture.debugElement.query(By.directive(ChartComponent))?.componentInstance as
      ChartComponent | undefined;
  const dataZoom = () => (chart()?.options()['dataZoom'] as { start: number; end: number }[])[0];
  /** "Pace /km ● 4:10": the run labels are only for screen readers. */
  const labels = () =>
    all('.graph-label').map((button) =>
      [button.querySelector('.metric'), ...button.querySelectorAll('.value')].map((node) =>
        node ? text(node).replace(/(Earlier|Later) · \d+ \w+ ?/, '') : '',
      ),
    );
  const strips = () =>
    all('.strip').map((strip) => ({
      label: strip.getAttribute('aria-label'),
      blocks: Array.from(strip.querySelectorAll<HTMLElement>('.lap')).map((block) => [
        block.style.left,
        block.style.width,
      ]),
    }));
  function move(x: number | null): void {
    chart()?.cursorChange.emit(x);
    fixture.detectChanges();
  }
  function click(index: number): void {
    all('.graph-label')[index].click();
    fixture.detectChanges();
  }

  it('R4 - label values at the cursor', () => {
    render();
    expect(labels()).toEqual([
      ['Pace /km', '—', '—'],
      ['Power W', '—', '—'],
      ['Heart rate bpm', '—', '—'],
      ['Cadence spm', '—', '—'],
    ]);

    const before = chart()?.options();
    move(0.9);
    expect(labels()).toEqual([
      ['Pace /km', '6:00', '5:00'],
      ['Power W', '201', '250'],
      ['Heart rate bpm', '141', '152'],
      ['Cadence spm', '171', '174'],
    ]);
    // Rebuilding the chart on every move would make it stutter.
    expect(chart()?.options()).toBe(before);

    move(1.9); // past the end of the later run, and without heart rate in the earlier one
    expect(labels()[0]).toEqual(['Pace /km', '3:58', '—']);
    expect(labels()[2]).toEqual(['Heart rate bpm', '—', '—']);
    move(null);
    expect(labels()[0]).toEqual(['Pace /km', '—', '—']);
  });

  it('R5 - collapsing a graph keeps its label and the x window', () => {
    render(comparison(), { zoom: 4 });
    chart()?.zoomChange.emit({ start: 50, end: 75 });
    fixture.detectChanges();

    click(1);
    expect(all('.graph-label').map((button) => button.getAttribute('aria-expanded'))).toEqual([
      'true',
      'false',
      'true',
      'true',
    ]);
    expect(chart()?.label()).toBe('Pace, heart rate and cadence of two runs by distance');
    expect(dataZoom()).toMatchObject({ start: 50, end: 75 });
    expect(localStorage.getItem(KEY)).toBe('["power"]');

    click(1);
    expect((chart()?.options()['grid'] as object[]).length).toBe(4);
    [0, 1, 2, 3].forEach(click);
    expect(chart()).toBeUndefined();
    expect(all('.graph-label').length).toBe(4);
  });

  it('R5 - collapsed graphs survive a reload, bad storage does not break', () => {
    localStorage.setItem(KEY, '["power","cadence","unknown"]');
    render();
    expect(chart()?.label()).toBe('Pace and heart rate of two runs by distance');

    for (const stored of ['{"power":true}', 'not json', 'null']) {
      localStorage.setItem(KEY, stored);
      render();
      expect((chart()?.options()['grid'] as object[]).length).toBe(4);
    }
  });

  it('R6 - a switched-off run leaves the labels, lines and strips', () => {
    render();
    chart()?.zoomChange.emit({ start: 10, end: 60 });
    set({ shown: [false, true] });

    expect(labels()[0]).toEqual(['Pace /km', '—']);
    expect(strips().map((strip) => strip.label)).toEqual(['Laps, Later · 24 Nov']);
    expect((chart()?.options()['series'] as object[]).length).toBe(4);
    expect(dataZoom()).toMatchObject({ start: 10, end: 60 });
  });

  it('R7 - strip blocks follow the axis', () => {
    render();
    expect(strips()).toEqual([
      {
        label: 'Laps, Earlier · 10 Nov',
        blocks: [
          ['0%', '50%'],
          ['50%', '50%'],
        ],
      },
      // The whole run: the shorter run's strip fills the width too.
      { label: 'Laps, Later · 24 Nov', blocks: [['0%', '100%']] },
    ]);
    const block = all('.lap')[1];
    const parts = ['.time', '.pace', '.meta', '.zone'].map((part) => block.querySelector(part));
    expect(parts.map((part) => (part ? text(part) : null))).toEqual([
      '4:00',
      '4:10',
      '165 285 W',
      'Z4 94%',
    ]);
    expect(block.querySelector<HTMLElement>('.zone')?.style.background).toBe('var(--color-zone-4)');
    const full = '4:00 · 4:10 /km · 285 W · 165 bpm · Z4 SubThreshold · 94% of LTHR';
    expect([block.title, block.getAttribute('aria-label')]).toEqual([full, full]);

    set({ axis: 'time' });
    expect(strips()[0].blocks).toEqual([
      ['0%', '60%'],
      ['60%', '40%'],
    ]);
    // Intervals: the later run's shorter rep is widened to the earlier run's, so the two cards end together.
    set({ view: 'intervals' });
    expect(strips().map((strip) => strip.blocks)).toEqual([[['0%', '100%']], [['0%', '100%']]]);
  });

  it('R7 - no strip without laps, and no zone without an LTHR', () => {
    const [earlier, later] = comparison().runs;
    const bare = lap({ zone: null, lthrPercent: null, powerWatts: null });
    render(
      comparison({
        zones: null,
        runs: [
          { ...earlier, laps: [] },
          { ...later, laps: [bare] },
        ],
      }),
    );
    expect(strips().map((strip) => strip.label)).toEqual(['Laps, Later · 24 Nov']);
    expect(all('.lap')[0].title).toBe('6:00 · 4:10 /km · 165 bpm');
    expect(all('.lap')[0].querySelector('.zone')).toBeNull();
  });

  it('R12 - metric hidden, no data or drawn', () => {
    const [earlier, later] = comparison().runs;
    const plain = { ...later, points: withoutPower(later.points) };
    render(comparison({ runs: [earlier, plain] }));
    move(0.9);
    expect(labels()[1]).toEqual(['Power W', '201', 'no data']);
    set({ shown: [false, true] });
    expect(labels()[1]).toEqual(['Power W', 'no data']);

    render(comparison({ runs: [{ ...earlier, points: withoutPower(earlier.points) }, plain] }));
    expect(labels().map(([metric]) => metric)).toEqual([
      'Pace /km',
      'Heart rate bpm',
      'Cadence spm',
    ]);
  });

  it('R12 - per-km pair has a dot per kilometre', () => {
    render(kmComparison({ resolution: 'splits' }));
    const series = chart()?.options()['series'] as { showSymbol: boolean }[];
    expect(series.every((line) => line.showSymbol)).toBe(true);
  });

  it('R18 - strips follow the zoom window', () => {
    render();
    const frame = () => {
      const style = all('.strip-frame')[0].style;
      return [style.left, style.width];
    };
    expect(frame()).toEqual(['0%', '100%']);

    set({ zoom: 2, window: { start: 0, end: 50 } });
    expect(frame()).toEqual(['0%', '200%']);
    const before = chart()?.options();
    chart()?.zoomChange.emit({ start: 25, end: 75 });
    fixture.detectChanges();
    expect(frame()).toEqual(['-50%', '200%']);
    expect(chart()?.options()).toBe(before);
  });
});
