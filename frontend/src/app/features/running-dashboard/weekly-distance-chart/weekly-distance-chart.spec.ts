import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { WeekTotal } from '../../../core/api/running-dashboard.models';
import { ChartComponent } from '../../../shared/chart/chart';
import { GraphRange } from '../../../shared/chart/graph-range';
import { stubCharts, week } from '../../../testing/dashboard-fixtures';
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

  function render(range: GraphRange, today = '2026-12-09', weeks = fourteenWeeks()) {
    const fixture = TestBed.createComponent(WeeklyDistanceChart);
    fixture.componentRef.setInput('weekly', { weeks });
    fixture.componentRef.setInput('today', today);
    fixture.componentRef.setInput('range', range);
    fixture.detectChanges();
    const chart = fixture.debugElement.query(By.directive(ChartComponent));
    const instance = chart?.componentInstance as ChartComponent | undefined;
    const labels = (instance?.options()['xAxis'] as { data: string[] } | undefined)?.data ?? [];
    return { element: fixture.nativeElement as HTMLElement, labels, label: instance?.label() };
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
});
