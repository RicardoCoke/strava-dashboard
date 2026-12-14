import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { PersonStore } from '../../core/person/person.store';
import { WeightPage } from './weight-page';

/** Keyed on the person, like `RecoveryShell`, so a flip never shows the previous person's weight. */
@Component({
  selector: 'app-weight-shell',
  imports: [WeightPage],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (person of [store.person()]; track person) {
      <app-weight-page />
    }
  `,
})
export class WeightShell {
  protected readonly store = inject(PersonStore);
}
