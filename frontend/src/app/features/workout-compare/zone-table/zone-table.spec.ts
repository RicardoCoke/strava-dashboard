import { TestBed } from '@angular/core/testing';
import { WorkoutCompareResponse } from '../../../core/api/workout-compare.models';
import { comparison } from '../../../testing/workout-compare-fixtures';
import { ShownRuns } from '../workout-compare.options';
import { ZoneTable } from './zone-table';

describe('ZoneTable (035)', () => {
  function render(
    data: WorkoutCompareResponse = comparison(),
    shown: ShownRuns = [true, true],
  ): HTMLElement {
    const fixture = TestBed.createComponent(ZoneTable);
    fixture.componentRef.setInput('data', data);
    fixture.componentRef.setInput('shown', shown);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  const texts = (root: ParentNode, selector: string) =>
    Array.from(root.querySelectorAll(selector)).map(
      (node) => node.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );

  it('R14 - zone table for both runs', () => {
    const el = render();
    expect(texts(el, 'thead th')).toEqual(['Zone', 'Earlier · 10 Nov', 'Later · 24 Nov']);
    const rows = Array.from(el.querySelectorAll('tbody tr'));
    expect(rows.length).toBe(7);
    expect(texts(rows[0], 'th, td')).toEqual([
      'Z1 Recovery 0–84%0–146 bpm',
      '30:00 60%',
      '30:00 60%',
    ]);
    expect(texts(rows[6], 'th, td')[1]).toBe('0:00 0%');
    const bar = rows[3].querySelector<HTMLElement>('.bar');
    expect([bar?.style.width, bar?.style.background]).toEqual(['8%', 'var(--color-zone-4)']);
    expect(el.querySelector('.note')).toBeNull();
  });

  it('R14 - one run, a run without stored heart rate, and no LTHR', () => {
    expect(texts(render(comparison(), [false, true]), 'thead th')).toEqual([
      'Zone',
      'Later · 24 Nov',
    ]);

    const [earlier, later] = comparison().runs;
    const missing = render(comparison({ runs: [{ ...earlier, zoneTime: null }, later] }));
    expect(texts(missing, 'tbody tr:first-child td')).toEqual(['—', '30:00 60%']);
    expect(texts(missing, '.note')).toEqual([
      'No heart-rate time stored for the Earlier · 10 Nov run.',
    ]);

    const noLthr = render(comparison({ zones: null }));
    expect(texts(noLthr, '.note')).toEqual([
      'Set LTHR_BPM in .env to see the time in heart-rate zones.',
    ]);
    expect(noLthr.querySelector('table')).toBeNull();
  });
});
