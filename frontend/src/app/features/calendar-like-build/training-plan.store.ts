import { Injectable, computed, inject, signal } from '@angular/core';
import { TrainingPlanService } from '../../core/api/training-plan.service';
import { sectionLoader } from '../../core/sync/section-loader';
import { PlanState, isTrainingPlanResponse, planErrorState } from './plan-view';

/**
 * The training plan for one dashboard page: one request shared by the "Progress" card and the
 * "Build calendar" card under it at the bottom. Provided by the page, so each visit loads it again.
 */
@Injectable()
export class TrainingPlanStore {
  private readonly service = inject(TrainingPlanService);
  private readonly current = signal<PlanState>({ kind: 'loading' });
  private readonly load = sectionLoader<PlanState>(this.current, {
    fetch: () => this.service.getTrainingPlan(),
    loaded: (body) => (isTrainingPlanResponse(body) ? { kind: 'loaded', data: body } : null),
    failed: planErrorState,
  });
  private started = false;

  readonly state = this.current.asReadonly();
  readonly data = computed(() => {
    const state = this.current();
    return state.kind === 'loaded' ? state.data : null;
  });
  readonly errorText = computed(() => {
    const state = this.current();
    return state.kind === 'error' ? (state.text ?? "Couldn't load your training plan.") : '';
  });

  /** Sends the request the first time it is called; later calls do nothing. */
  ensureLoaded(): void {
    if (!this.started) {
      this.started = true;
      this.load();
    }
  }

  retry(): void {
    this.load();
  }
}
