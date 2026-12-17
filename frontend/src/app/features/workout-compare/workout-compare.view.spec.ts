import { formatDate } from '@angular/common';
import { CoarseReason } from '../../core/api/workout-compare.models';
import {
  COMPARE_RUNS,
  PIECES,
  comparison,
  kmComparison,
  lap,
} from '../../testing/workout-compare-fixtures';
import {
  coarseNote,
  hasNoPoints,
  lapText,
  lapTitle,
  listRowText,
  missingPointsNote,
  promptText,
  showDriftFootnote,
  statsHeaders,
  statsRows,
  tableHeaders,
  tableNote,
  tableRows,
  tableTitle,
  typeLabel,
  viewNote,
} from './workout-compare.view';

describe('workout compare view', () => {
  it('R3 - row text, name and treadmill tag', () => {
    expect(listRowText(COMPARE_RUNS[0])).toBe('Tue 24 Nov · 8x3min · 10.1 km · 5:06 /km');
    expect(listRowText(COMPARE_RUNS[2])).toBe('Sun 8 Nov · Easy · 10.1 km · — /km');
    expect([typeLabel('easy'), typeLabel('long'), typeLabel('5x6min')]).toEqual([
      'Easy',
      'Long',
      '5x6min',
    ]);
  });

  it('R3 - prompt for zero and one selected runs', () => {
    expect(promptText(0)).toBe('Pick two runs to compare.');
    expect(promptText(1)).toBe('Pick one more run to compare.');
  });

  it('R7 - coarse note text per reason', () => {
    const retryAfter = '2026-11-26T08:15:00Z';
    const time = formatDate(retryAfter, 'HH:mm', 'en-US');
    const note = (reason: CoarseReason, runId: number | null = null, retry: string | null = null) =>
      coarseNote(
        comparison({ resolution: 'splits', coarse: { reason, runId, retryAfter: retry } }),
      );
    const prefix = 'Showing per-km splits, which are coarser than second-by-second data: ';

    expect(coarseNote(comparison())).toBeNull();
    expect(note('beforeGarmin', 1)).toBe(
      `${prefix}the Earlier · 10 Nov run was synced from Strava, which kept no detailed data.`,
    );
    expect(note('noDetailFile', 2)).toBe(
      `${prefix}Garmin Connect has no detailed data for the Later · 24 Nov run.`,
    );
    expect(note('callLimit', null, retryAfter)).toBe(
      `${prefix}the Garmin Connect call limit is used up. Try again after ${time}.`,
    );
    expect(note('rateLimited', null, retryAfter)).toBe(
      `${prefix}Garmin Connect is limiting requests. Try again after ${time}.`,
    );
    expect(note('rateLimited')).toBe(
      `${prefix}Garmin Connect is limiting requests. Try again later.`,
    );
    expect(note('garminUnavailable')).toBe(`${prefix}couldn't reach Garmin Connect.`);
    expect(note('notConfigured')).toBe(`${prefix}Garmin Connect isn't set up for this person.`);
  });

  it('R7 - missing points notes', () => {
    const data = comparison();
    const oneEmpty = comparison({ runs: [{ ...data.runs[0], points: [] }, data.runs[1]] });
    const bothEmpty = comparison({
      runs: [
        { ...data.runs[0], points: [] },
        { ...data.runs[1], points: [] },
      ],
    });

    expect(missingPointsNote(data)).toBeNull();
    expect(missingPointsNote(oneEmpty)).toBe('No per-km data for the Earlier · 10 Nov run.');
    expect(hasNoPoints(oneEmpty)).toBe(false);
    expect(hasNoPoints(bothEmpty)).toBe(true);
  });

  it('R8 - stats table formats and drift footnote', () => {
    const data = comparison();

    expect(statsHeaders(data)).toEqual([
      { label: 'Earlier · 10 Nov', detail: '5x6min threshold' },
      { label: 'Later · 24 Nov', detail: '8x3min hills' },
    ]);
    expect(statsRows(data)).toEqual([
      { label: 'Distance', values: ['11.2 km', '10.1 km'] },
      { label: 'Moving time', values: ['58:00', '51:30'] },
      { label: 'Avg pace', values: ['5:11 /km', '5:06 /km'] },
      { label: 'Avg HR', values: ['149 bpm', '147 bpm'] },
      { label: 'Elevation gain', values: ['38 m', '25 m'] },
      { label: 'Efficiency factor', values: ['1.30', '1.33'] },
      { label: 'HR drift', values: ['—', '+3.8%'] },
    ]);
    expect(showDriftFootnote(data)).toBe(true);
  });

  it('035 R11 - table cells and differences', () => {
    const data = comparison();

    expect(tableTitle(data)).toBe('Reps');
    expect(tableHeaders(data)).toEqual([
      { label: 'Earlier · 10 Nov', detail: '5x6min as 3-min pieces' },
      { label: 'Later · 24 Nov', detail: '8x3min' },
    ]);
    expect(tableRows(data)).toEqual([
      {
        number: 'All',
        values: [
          ['4:12 /km', '166 bpm', '285 W', '178 spm'],
          ['4:04 /km', '163 bpm', '290 W', '178 spm'],
        ],
        difference: ['8 s/km faster', '−3 bpm', '+5 W', '0 spm'],
      },
      {
        number: '1',
        values: [['4:11 /km', '168 bpm', '285 W'], ['4:13 /km']],
        difference: ['2 s/km slower'],
      },
      { number: '2', values: [['4:10 /km', '171 bpm'], ['—']], difference: [] },
    ]);
    expect(tableRows(comparison({ table: { ...PIECES, average: null, rows: [] } }))).toEqual([]);
  });

  it('035 R11 - kilometres, and why two workouts are not compared per rep', () => {
    expect(tableTitle(kmComparison())).toBe('Kilometres');
    expect(tableHeaders(kmComparison())[0].detail).toBe('5x6min');
    expect([tableNote(comparison()), tableNote(kmComparison())]).toEqual([null, null]);
    expect(
      tableNote(kmComparison({ intervalsUnavailable: { reason: 'noDetailedData', runId: null } })),
    ).toBe("Showing kilometres: these reps can't be compared without second-by-second data.");
    expect(
      tableNote(kmComparison({ intervalsUnavailable: { reason: 'repsNotFound', runId: 1 } })),
    ).toBe("Showing kilometres: couldn't find the 5x6min reps in the Earlier · 10 Nov run.");
  });

  it('035 R10 - disabled switch says why', () => {
    const note = (reason: 'notBothWorkouts' | 'noDetailedData' | 'repsNotFound', runId = 1) =>
      viewNote(kmComparison({ intervalsUnavailable: { reason, runId } }));
    expect(viewNote(comparison())).toBeNull();
    expect(note('notBothWorkouts')).toBe('Intervals only needs two interval workouts.');
    expect(note('noDetailedData')).toBe(
      'Intervals only needs second-by-second data for both runs.',
    );
    expect(note('repsNotFound', 2)).toBe(
      "Couldn't find the 8x3min reps in the Later · 24 Nov run.",
    );
  });

  it('035 R7 - lap text leaves out what is missing', () => {
    const zones = comparison().zones;
    expect(lapText(lap())).toEqual({
      time: '6:00',
      pace: '4:10',
      heartRate: '165',
      power: '285 W',
      zone: 4,
      percent: '94%',
    });
    expect(lapTitle(lap(), zones)).toBe(
      '6:00 · 4:10 /km · 285 W · 165 bpm · Z4 SubThreshold · 94% of LTHR',
    );
    const bare = lap({
      paceSecondsPerKm: null,
      powerWatts: null,
      heartRateBpm: null,
      zone: null,
      lthrPercent: null,
    });
    expect([lapText(bare), lapTitle(bare, null)]).toEqual([
      { time: '6:00', pace: null, heartRate: null, power: null, zone: null, percent: null },
      '6:00',
    ]);
  });
});
