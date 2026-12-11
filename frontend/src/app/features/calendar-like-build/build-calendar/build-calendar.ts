import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  input,
  viewChild,
} from '@angular/core';
import { RunWeatherDay } from '../../../core/api/run-weather.models';
import { BuildProgress, PlanWeek } from '../../../core/api/training-plan.models';
import { PersonStore } from '../../../core/person/person.store';
import { scrollTargetWeekIndex, weekRows } from '../plan-view';

@Component({
  selector: 'app-build-calendar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="scroller" #scroller>
      @for (week of rows(); track week.index) {
        <div
          class="week"
          [class.current-week]="week.isCurrentWeek"
          [attr.aria-current]="week.isCurrentWeek ? 'true' : null"
          [attr.data-week-index]="week.index"
        >
          <div class="summary">
            <span class="week-label">{{ week.label }}</span>
            @if (week.isCurrentWeek) {
              <span class="tag">This week</span>
            }
            <span class="week-km">{{ week.kmText }}</span>
            @if (week.splitText; as split) {
              <span class="week-split">{{ split }}</span>
            }
          </div>
          @for (day of week.days; track day.date) {
            <div
              class="day"
              [class.key-workout]="day.isKeyWorkout"
              [class.brick]="day.isBrick"
              [class.rest]="day.isRest"
              [class.race]="day.raceLabel !== null"
              [class.marathon]="day.isMarathon"
              [class.today]="day.isToday"
              [class.past]="day.isPast"
              [attr.aria-current]="day.isToday ? 'date' : null"
            >
              <span class="date">{{ day.dateText }}</span>
              <div class="body">
                @if (day.isToday) {
                  <span class="badge">Today</span>
                }
                @if (day.raceLabel) {
                  <span class="badge race-badge">{{ day.raceLabel }}</span>
                }
                @if (day.isBrick) {
                  <span class="badge brick-badge">Brick</span>
                }
                @if (day.isRest) {
                  <span class="session">Rest</span>
                } @else {
                  <div class="sessions" [class.halves]="day.sessionParts.length === 2">
                    @for (part of day.sessionParts; track $index) {
                      <span class="session">
                        @if (day.sessionParts.length === 2) {
                          <span class="visually-hidden">{{ $first ? 'AM ' : 'PM ' }}</span>
                        }
                        @for (piece of part; track $index) {
                          @if ($odd) {
                            <svg
                              class="bike"
                              viewBox="0 0 24 24"
                              role="img"
                              aria-label="Bike"
                              fill="none"
                              stroke="currentColor"
                              stroke-width="1.75"
                              stroke-linecap="round"
                              stroke-linejoin="round"
                            >
                              <circle cx="5.5" cy="17" r="3.5" />
                              <circle cx="18.5" cy="17" r="3.5" />
                              <path
                                d="M5.5 17H11L9 10M5.5 17 9 10H16L18.5 17M11 17 16 10 15 7H17.5M7 8H10M9 10 8.5 8"
                              />
                            </svg>
                          } @else {
                            <span>{{ piece }}</span>
                          }
                        }
                      </span>
                    }
                  </div>
                  @if (day.note) {
                    <span class="day-note">{{ day.note }}</span>
                  }
                  <span class="numbers">{{
                    day.minutesText ? day.minutesText + ' · ' + day.kmText : day.kmText
                  }}</span>
                }
                @if (day.weather; as weather) {
                  <span class="weather" [attr.data-condition]="weather.condition">
                    <svg
                      viewBox="0 0 24 24"
                      width="18"
                      height="18"
                      role="img"
                      fill="currentColor"
                      [attr.aria-label]="weather.label"
                    >
                      @switch (weather.condition) {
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
                          <path
                            d="M7 15a4 4 0 0 1-.6-7.95A5.5 5.5 0 0 1 17 6.1 4.5 4.5 0 0 1 17 15z"
                          />
                          <path
                            d="M8 18l-1 3M13 18l-1 3M18 18l-1 3"
                            stroke="currentColor"
                            stroke-width="2"
                            stroke-linecap="round"
                          />
                        }
                      }
                    </svg>
                    @if (weather.rainText) {
                      <span class="rain-mm">{{ weather.rainText }}</span>
                    }
                  </span>
                }
              </div>
            </div>
          }
        </div>
      }
    </div>
  `,
  styleUrl: './build-calendar.scss',
})
export class BuildCalendar {
  readonly weeks = input.required<PlanWeek[]>();
  readonly progress = input.required<BuildProgress>();
  readonly weather = input<RunWeatherDay[]>([]);

  private readonly person = inject(PersonStore).person;
  protected readonly rows = computed(() => weekRows(this.weeks(), this.weather(), this.person()));
  private readonly scroller = viewChild.required<ElementRef<HTMLElement>>('scroller');

  constructor() {
    // Open the calendar on the current week without scrolling the page itself.
    afterNextRender(() => {
      const container = this.scroller().nativeElement;
      const index = scrollTargetWeekIndex(this.progress(), this.weeks());
      const row = container.querySelector<HTMLElement>(`[data-week-index="${index}"]`);
      if (row) {
        container.scrollTop = row.offsetTop;
      }
    });
  }
}
