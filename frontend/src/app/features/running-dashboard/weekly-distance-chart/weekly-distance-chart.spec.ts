import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { WeekTotal, WeeklyDistance } from '../../../core/api/running-dashboard.models';
import { LoadZones } from '../../../core/api/training-load.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { GraphRange } from '../../../shared/chart/graph-range';
import { LTHR_175_ZONES, stubCharts, week } from '../../../testing/dashboard-fixtures';
import { WeeklyDistanceChart } from './weekly-distance-chart';

function addDays(iso: string, days: number): string {
  const [year, month, day] = iso.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, day + days)).toISOString().slice(0, 10);
}

/** 14 weeks as the backend sends them for today in the week of Mon 7 Dec 2026, labelled by weekStart. */
function fourteenWeeks(runCount = 3): WeekTotal[] {
  return Array.from({ length: 14 }, (_, index) => {
    const weekStart = addDays('2026-09-07', index * 7);
    return week({
      weekStart,
      weekEnd: addDays(weekStart, 6),
      label: weekStart,
      runCount,
      isCurrentWeek: index === 13,
    });
  });
}

describe('WeeklyDistanceChart graph range (028)', () => {
  beforeEach(() => stubCharts());

  function render(
    range: GraphRange,
    today = '2026-12-09',
    weeks = fourteenWeeks(),
    zones: LoadZones | null = LTHR_175_ZONES,
  ) {
    const fixture = TestBed.createComponent(WeeklyDistanceChart);
    fixture.componentRef.setInput('weekly', { weeks, zones } satisfies WeeklyDistance);
    fixture.componentRef.setInput('today', today);
    fixture.componentRef.setInput('range', range);
    fixture.detectChanges();
    const chart = fixture.debugElement.query(By.directive(ChartComponent));
    const instance = chart?.componentInstance as ChartComponent | undefined;
    const options = instance?.options();
    const labels = (options?.['xAxis'] as { data: string[] } | undefined)?.data ?? [];
    const element = fixture.nativeElement as HTMLElement;
    const note = element.querySelector('.note')?.textContent?.trim();
    return { element, labels, label: instance?.label(), options, note };
  }

  it('R2 - default shows the last 9 of 14 weeks', () => {
    const { labels, label } = render('default');
    expect(labels.length).toBe(9);
    expect([labels[0], labels.at(-1)]).toEqual(['2026-10-12', '2026-12-07']);
    expect(label).toBe('Running kilometres per week, last 9 weeks');
  });

  it('R4 - shows whole weeks overlapping the period', () => {
    expect(render(30).labels).toEqual([
      '2026-11-09',
      '2026-11-16',
      '2026-11-23',
      '2026-11-30',
      '2026-12-07',
    ]);
    expect(render(60).labels[0]).toBe('2026-10-05');
    expect(render(60).labels.length).toBe(10);
    expect(render(90).labels.length).toBe(14);
    expect(render(30).label).toBe('Running kilometres per week, last 30 days');
  });

  it('R4 - 90d on a Saturday shows 13 weeks', () => {
    const { labels } = render(90, '2026-12-12');
    expect(labels.length).toBe(13);
    expect(labels[0]).toBe('2026-09-14');
  });

  it('R7 - shows no-data text when the period is empty', () => {
    const weeks = fourteenWeeks().map((item, index) =>
      index >= 9 ? { ...item, runCount: 0 } : item,
    );
    const { element } = render(30, '2026-12-09', weeks);
    expect(element.textContent).toContain('No data in the last 30 days');
    expect(element.querySelector('app-chart')).toBeNull();
    expect(render('default', '2026-12-09', fourteenWeeks(0)).element.textContent).toContain(
      'No runs in the last 9 weeks',
    );
  });

  // Feature 030: zone bars.
  it('R10 - shows the training load zones label under the chart', () => {
    const { element } = render('default');
    const note = element.querySelector('app-chart + p.note');
    expect(note?.textContent?.trim()).toBe(
      'Zones from LTHR 175 bpm: easy < 153 · subT 153–175 · hard > 175',
    );
  });

  it('R6 - shows the LTHR hint under the chart', () => {
    const plain = fourteenWeeks().map((item) => ({ ...item, zoneSplit: null }));
    expect(render('default', '2026-12-09', plain, null).note).toBe(
      'Set LTHR_BPM in .env to colour the bars by heart-rate zone.',
    );
  });

  it('R10 - no note or legend with an empty text', () => {
    const { element, options } = render('default', '2026-12-09', fourteenWeeks(0));
    expect(element.querySelector('.note')).toBeNull();
    expect(options).toBeUndefined();
  });

  it('R11 - 30d shows five zoned weeks with the outline last', () => {
    const { options, note } = render(30);
    const series = options?.['series'] as { name: string; data: unknown[] }[];
    expect(series.map((s) => s.data.length)).toEqual([5, 5, 5, 5, 5]);
    expect(series[4].data).toEqual([null, null, null, null, 32.4]);
    expect(options?.['legend']).toBeDefined();
    expect(note).toContain('Zones from LTHR 175 bpm');
  });
});
