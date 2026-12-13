import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RunWeatherDay, WeatherCondition } from '../../core/api/run-weather.models';
import { formatOneDecimal } from '../format/numbers';

const WEATHER_LABELS: Record<WeatherCondition, string> = {
  sun: 'Forecast 09:00-11:00: sunny',
  cloud: 'Forecast 09:00-11:00: cloudy',
  rain: 'Forecast 09:00-11:00: rain',
};

/** What both calendars show for the 09:00-11:00 forecast of a day. */
export interface WeatherCell {
  condition: WeatherCondition;
  label: string;
  /** "1.2 mm" on rain days, otherwise null. */
  rainText: string | null;
}

export function weatherCell(day: RunWeatherDay): WeatherCell {
  return {
    condition: day.condition,
    label: WEATHER_LABELS[day.condition],
    rainText: day.rainMm === null ? null : `${formatOneDecimal(day.rainMm)} mm`,
  };
}

/** The 09:00-11:00 forecast icon (018), shared by the build calendar (004) and the calendar tab (031). */
@Component({
  selector: 'app-weather-icon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg
      viewBox="0 0 24 24"
      width="18"
      height="18"
      role="img"
      fill="currentColor"
      [attr.aria-label]="label()"
    >
      @switch (condition()) {
        @case ('sun') {
          <circle cx="12" cy="12" r="5" />
          <path
            d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
          />
        }
        @case ('cloud') {
          <path d="M7 19a4.5 4.5 0 0 1-.7-8.9 6 6 0 0 1 11.5-.9A5 5 0 0 1 17 19z" />
        }
        @case ('rain') {
          <path d="M7 15a4 4 0 0 1-.6-7.95A5.5 5.5 0 0 1 17 6.1 4.5 4.5 0 0 1 17 15z" />
          <path
            d="M8 18l-1 3M13 18l-1 3M18 18l-1 3"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
          />
        }
      }
    </svg>
  `,
  styles: `
    :host {
      display: inline-flex;
    }
  `,
})
export class WeatherIcon {
  readonly condition = input.required<WeatherCondition>();
  readonly label = input.required<string>();
}
