import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { isGymResponse } from '../../core/api/gym.models';
import { GymService } from '../../core/api/gym.service';
import { sectionLoader } from '../../core/sync/section-loader';
import { NavMenu } from '../../shared/nav-menu/nav-menu';
import { PersonSwitch } from '../../shared/person-switch/person-switch';
import { RingSpinner } from '../../shared/spinner/ring-spinner';
import { WeeklySummaryBell } from '../weekly-summary/weekly-summary-bell';
import { GymState, blockSummary, gymStateFromError, setsText } from './gym.view';

/** The gym workouts as a compact sheet, with working sets per muscle group (feature 036). Read-only. */
@Component({
  selector: 'app-gym-page',
  imports: [NavMenu, PersonSwitch, RingSpinner, WeeklySummaryBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './gym-page.html',
  styleUrl: './gym-page.scss',
})
export class GymPage implements OnInit {
  private readonly service = inject(GymService);

  protected readonly blockSummary = blockSummary;
  protected readonly state = signal<GymState>({ kind: 'loading' });
  protected readonly selected = signal(0);
  protected readonly workouts = computed(() => {
    const state = this.state();
    return state.kind === 'loaded' ? state.data.workouts : [];
  });
  protected readonly workout = computed(() => this.workouts()[this.selected()] ?? null);
  protected readonly totalText = computed(
    () => `Total ${setsText(this.workout()?.totalSets ?? 0)}`,
  );
  protected readonly errorText = computed(() => {
    const state = this.state();
    return (state.kind === 'error' && state.text) || "Couldn't load the gym workouts.";
  });

  protected readonly load = sectionLoader<GymState>(this.state, {
    fetch: () => this.service.getGym(),
    loaded: (body) => (isGymResponse(body) ? { kind: 'loaded', data: body } : null),
    failed: gymStateFromError,
  });

  ngOnInit(): void {
    this.load();
  }
}
