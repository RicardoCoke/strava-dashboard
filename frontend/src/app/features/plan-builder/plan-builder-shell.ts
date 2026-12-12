import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { PersonStore } from '../../core/person/person.store';
import { PlanBuilderPage } from './plan-builder-page';

/** Keyed on the person, like `RecoveryShell`: a flip starts a fresh builder with that person's paces (AC13.2). */
@Component({
  selector: 'app-plan-builder-shell',
  imports: [PlanBuilderPage],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (person of [store.person()]; track person) {
      <app-plan-builder-page />
    }
  `,
})
export class PlanBuilderShell {
  protected readonly store = inject(PersonStore);
}
