import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { WorkoutCompareResponse } from '../../../core/api/workout-compare.models';
import { formatRaceTime } from '../../../shared/format/duration';
import { ShownRuns } from '../workout-compare.options';
import { runLabels } from '../workout-compare.view';

/** Each run's time in the seven heart-rate zones, side by side (feature 035). Always over the whole run. */
@Component({
  selector: 'app-zone-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card">
      <h2>Time in zones</h2>
      @if (data().zones; as zones) {
        <table>
          <thead>
            <tr>
              <th scope="col">Zone</th>
              @for (run of runs(); track run.label) {
                <th scope="col">{{ run.label }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (zone of zones.zones; track zone.name; let i = $index) {
              <tr>
                <th scope="row">
                  Z{{ i + 1 }} {{ zone.name }}
                  <span class="detail">{{ zone.percentRange }}</span>
                  <span class="detail">{{ zone.bpmRange }} bpm</span>
                </th>
                @for (run of runs(); track run.label) {
                  <td>
                    @if (run.zoneTime; as time) {
                      <div class="track">
                        <div
                          class="bar"
                          [style.width.%]="time[i].percent"
                          [style.background]="'var(--color-zone-' + (i + 1) + ')'"
                        ></div>
                      </div>
                      {{ formatTime(time[i].seconds) }}
                      <span class="share">{{ time[i].percent }}%</span>
                    } @else {
                      —
                    }
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
        @for (run of runs(); track run.label) {
          @if (!run.zoneTime) {
            <p class="note">No heart-rate time stored for the {{ run.label }} run.</p>
          }
        }
      } @else {
        <p class="note">Set LTHR_BPM in .env to see the time in heart-rate zones.</p>
      }
    </section>
  `,
  styleUrl: '../compare-table.scss',
  styles: `
    .track {
      height: 0.5rem;
      margin: 0.25rem 0;
      border-radius: 4px;
      overflow: hidden;
      background: var(--color-surface-raised);
    }

    .bar {
      height: 100%;
    }

    .share {
      color: var(--color-text-muted);
    }
  `,
})
export class ZoneTable {
  readonly data = input.required<WorkoutCompareResponse>();
  readonly shown = input.required<ShownRuns>();

  protected readonly formatTime = formatRaceTime;
  protected readonly runs = computed(() => {
    const labels = runLabels(this.data());
    return this.data()
      .runs.map((run, i) => ({ label: labels[i], zoneTime: run.zoneTime }))
      .filter((_, i) => this.shown()[i]);
  });
}
