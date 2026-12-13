import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';
import { WeatherIcon } from '../../../shared/weather-icon/weather-icon';
import { CalendarWeekRow } from '../calendar.view';

/** One Monday-Sunday row of the calendar: the week summary, then a tile per day with its runs (031). */
@Component({
  selector: 'app-calendar-week',
  imports: [WeatherIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let week = row();
    <section
      class="week"
      [class.current-week]="week.kind === 'current'"
      [class.collapsed]="collapsed()"
      [attr.aria-label]="'Week ' + week.label"
    >
      <div class="week-summary">
        <button
          type="button"
          class="week-toggle"
          [attr.aria-expanded]="!collapsed()"
          (click)="collapsed.set(!collapsed())"
        >
          <svg class="chevron" aria-hidden="true" viewBox="0 0 24 24" width="12" height="12">
            <path
              d="M6 9l6 6 6-6"
              fill="none"
              stroke="currentColor"
              stroke-width="2.5"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
          <span class="week-label">{{ week.label }}</span>
        </button>
        @if (week.tag; as tag) {
          <span class="tag">{{ tag }}</span>
        }
        @if (week.summary; as summary) {
          <dl>
            @for (item of summary; track item.label) {
              <div>
                <dt>{{ item.label }}</dt>
                <dd [class.warning]="item.warning">{{ item.value }}</dd>
              </div>
            }
          </dl>
        }
      </div>
      @for (day of collapsed() ? [] : week.days; track day.date) {
        <div
          class="day"
          [class.today]="day.isToday"
          [attr.aria-current]="day.isToday ? 'date' : null"
        >
          <div class="day-head">
            <span class="day-date">{{ day.dateText }}</span>
            @if (day.isToday) {
              <span class="badge">Today</span>
            }
          </div>
          @if (day.weather; as weather) {
            <div class="weather" [attr.data-condition]="weather.condition">
              <app-weather-icon [condition]="weather.condition" [label]="weather.label" />
              @if (weather.rainText) {
                <span class="rain-mm">{{ weather.rainText }}</span>
              }
              @if (weather.tempText) {
                <span class="temp">{{ weather.tempText }}</span>
              }
              @if (weather.windText) {
                <span class="wind" role="img" [attr.aria-label]="weather.windLabel">
                  @if (weather.arrowDeg !== null) {
                    <svg
                      aria-hidden="true"
                      viewBox="0 0 24 24"
                      width="14"
                      height="14"
                      [style.transform]="'rotate(' + weather.arrowDeg + 'deg)'"
                    >
                      <path
                        d="M12 20V5M6 10l6-6 6 6"
                        fill="none"
                        stroke="currentColor"
                        stroke-width="2.5"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                      />
                    </svg>
                  }
                  {{ weather.windText }}
                </span>
              }
            </div>
          }
          @for (run of day.runs; track run.id) {
            <div class="run-card">
              <div class="run-head">
                <span class="run-time">{{ run.timeText }}</span>
                <span class="run-km">{{ run.kmText }}</span>
              </div>
              <span class="run-hr">{{ run.hrText }}</span>
              <span class="run-pace">{{ run.paceText }}</span>
              @if (run.gapText) {
                <span class="run-gap">{{ run.gapText }}</span>
              }
              <span class="run-load">{{ run.loadText }}</span>
              @if (run.zoneBar; as bar) {
                <div class="zone-bar" role="img" [attr.aria-label]="bar.label">
                  @for (segment of bar.segments; track segment.zone) {
                    <span
                      class="zone"
                      [attr.data-zone]="segment.zone"
                      [style.flex-grow]="segment.seconds"
                    ></span>
                  }
                </div>
              }
              <span class="run-name">{{ run.name }}</span>
            </div>
          }
        </div>
      }
    </section>
  `,
  styleUrl: './calendar-week.scss',
})
export class CalendarWeek {
  readonly row = input.required<CalendarWeekRow>();
  /** Kept across quiet reloads and "load older", since the page tracks rows by weekStart. */
  protected readonly collapsed = signal(false);
}
