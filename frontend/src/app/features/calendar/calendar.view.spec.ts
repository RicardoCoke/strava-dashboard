import {
  TOTALS,
  calendarResponse,
  calendarRun,
  calendarWeek,
  weatherDay,
} from '../../testing/calendar-fixtures';
import { calendarRows, rampText, runCard, dayWeather, weekSummary, zoneBar } from './calendar.view';

describe('calendar view', () => {
  it('R6 - run card texts and null dashes', () => {
    expect(runCard(calendarRun({ gapSecondsPerKm: 299 }))).toEqual(
      expect.objectContaining({
        timeText: '50:10',
        kmText: '10.0 km',
        hrText: '152 bpm',
        paceText: '5:01 /km',
        gapText: 'GAP 4:59 /km',
        loadText: 'Load 72.2',
        name: 'Tempo',
      }),
    );
    expect(runCard(calendarRun({ movingTimeSeconds: 5530 })).timeText).toBe('1:32:10');
    const empty = runCard(
      calendarRun({
        movingTimeSeconds: null,
        averageHeartRateBpm: null,
        paceSecondsPerKm: null,
        load: null,
        zoneSeconds: null,
        name: '  ',
      }),
    );
    expect([empty.timeText, empty.hrText, empty.paceText, empty.loadText]).toEqual([
      '—',
      '— bpm',
      '— /km',
      'Load —',
    ]);
    expect(empty.gapText).toBeNull();
    expect(empty.zoneBar).toBeNull();
    expect(empty.name).toBe('Run');
  });

  it('R6 - zone bar segments and label', () => {
    expect(zoneBar({ easy: 1800, subt: 1100, hard: 110 })).toEqual({
      segments: [
        { zone: 'easy', seconds: 1800 },
        { zone: 'subt', seconds: 1100 },
        { zone: 'hard', seconds: 110 },
      ],
      label: 'Time in zones: easy 30 min, subT 18 min, hard 2 min',
    });
    expect(zoneBar({ easy: 0, subt: 0, hard: 0 })).toBeNull();
    expect(zoneBar(null)).toBeNull();
  });

  it('R9 - week summary rows, tags and ramp warning', () => {
    expect(weekSummary(calendarWeek('2026-12-07', 'current'))).toEqual([
      { label: 'Time', value: '1:32:10', warning: false },
      { label: 'Distance', value: '18.0 km', warning: false },
      { label: 'Load', value: '114.2', warning: false },
      { label: 'Elevation', value: '64 m', warning: false },
      { label: 'Fitness', value: '41.3', warning: false },
      { label: 'Fatigue', value: '52.6', warning: false },
      { label: 'Form', value: '-11.3', warning: false },
      { label: 'Ramp', value: '+12%', warning: true },
      { label: 'Zone mix', value: 'Pyramid', warning: false },
    ]);
    const nulls = {
      ...calendarWeek('2026-11-30', 'past'),
      totals: {
        ...TOTALS,
        load: null,
        elevationGainMeters: null,
        fitness: null,
        fatigue: null,
        form: null,
        rampPercent: null,
        rampWarning: false,
        zoneMix: null,
      },
    };
    expect(
      weekSummary(nulls)
        ?.slice(2)
        .map((item) => item.value),
    ).toEqual(Array(7).fill('—'));
    expect(weekSummary(calendarWeek('2026-12-14', 'next'))).toBeNull();
    expect([12, -5, 0, null].map(rampText)).toEqual(['+12%', '-5%', '0%', '—']);

    const rows = calendarRows(calendarResponse(2), []);
    expect(rows.map((row) => [row.label, row.tag])).toEqual([
      ['14 Dec – 20 Dec', 'Next week'],
      ['7 Dec – 13 Dec', 'This week'],
      ['30 Nov – 6 Dec', null],
    ]);
  });

  it('R11 - weather cell icon, rain, temperature and wind arrow', () => {
    expect(dayWeather(weatherDay('2026-12-14'))).toEqual({
      condition: 'rain',
      label: 'Forecast 09:00-11:00: rain',
      rainText: '1.2 mm',
      tempText: '4–11°C',
      windText: '18 km/h',
      windLabel: 'Wind up to 18 km/h from NW',
      arrowDeg: 132,
    });
    const calm = dayWeather(
      weatherDay('2026-12-14', {
        condition: 'sun',
        rainMm: null,
        tempMinC: null,
        windFromDeg: null,
        windFrom: null,
      }),
    );
    expect([calm?.rainText, calm?.tempText, calm?.arrowDeg]).toEqual([null, null, null]);
    expect(calm?.windLabel).toBe('Wind up to 18 km/h');
    expect(dayWeather(weatherDay('2026-12-14', { windKmh: null }))?.windText).toBeNull();
    expect(dayWeather(undefined)).toBeNull();
  });
});
