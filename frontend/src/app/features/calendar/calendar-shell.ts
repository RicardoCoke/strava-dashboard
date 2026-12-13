import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { PersonStore } from '../../core/person/person.store';
import { CalendarPage } from './calendar-page';

/** Keyed on the person, like `RecoveryShell`, so a flip never shows the previous person's runs. */
@Component({
  selector: 'app-calendar-shell',
  imports: [CalendarPage],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (person of [store.person()]; track person) {
      <app-calendar-page />
    }
  `,
})
export class CalendarShell {
  protected readonly store = inject(PersonStore);
}
