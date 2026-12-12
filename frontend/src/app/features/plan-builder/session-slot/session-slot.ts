import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DraftSession, SessionType } from '../../../core/api/plan-builder.models';
import { formatTwoDecimals } from '../../../shared/format/numbers';

type NumberField = 'km' | 'minutes' | 'wuCdMinutes' | 'reps' | 'repMinutes';

interface FieldSpec {
  key: NumberField;
  label: string;
  /** The accessible name's last word(s), when the visible label isn't enough. */
  name: string;
  min: number;
  max: number;
  step: number;
}

const KM: FieldSpec = { key: 'km', label: 'km', name: 'km', min: 0.01, max: 300, step: 0.01 };
const MINUTES: FieldSpec = { key: 'minutes', label: 'min', name: 'min', min: 1, max: 720, step: 1 };
const SUBT: FieldSpec[] = [
  { key: 'wuCdMinutes', label: 'WU/CD min', name: 'WU/CD min', min: 0, max: 180, step: 1 },
  { key: 'reps', label: 'reps', name: 'reps', min: 1, max: 50, step: 1 },
  { key: 'repMinutes', label: '× min', name: 'min per rep', min: 1, max: 60, step: 1 },
];

/** The inputs each type uses (AC5.2). */
const FIELDS: Record<SessionType, FieldSpec[]> = {
  easy: [KM, MINUTES],
  long: [KM, MINUTES],
  subt: SUBT,
  race: [KM],
  bike: [MINUTES],
  swim: [MINUTES],
  gym: [MINUTES],
};

const TYPES: readonly { value: SessionType | 'rest'; label: string }[] = [
  { value: 'rest', label: 'Rest' },
  { value: 'easy', label: 'Easy' },
  { value: 'long', label: 'Long' },
  { value: 'subt', label: 'SubT' },
  { value: 'race', label: 'Race' },
  { value: 'bike', label: 'Bike' },
  { value: 'swim', label: 'Swim' },
  { value: 'gym', label: 'Gym' },
];

const EMPTY: Omit<DraftSession, 'type'> = {
  km: null,
  minutes: null,
  wuCdMinutes: null,
  reps: null,
  repMinutes: null,
};

/** One AM or PM slot: a type select and that type's inputs (027 R5). */
@Component({
  selector: 'app-session-slot',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <select
      [attr.aria-label]="name() + ' session'"
      [attr.aria-invalid]="issues().length > 0 ? 'true' : null"
      (change)="setType($event)"
    >
      @for (type of types; track type.value) {
        <option [value]="type.value" [selected]="(session()?.type ?? 'rest') === type.value">
          {{ type.label }}
        </option>
      }
    </select>
    @if (session(); as current) {
      <div class="fields">
        @for (field of fields(); track field.key) {
          <label>
            <input
              type="number"
              inputmode="decimal"
              [min]="field.min"
              [max]="field.max"
              [step]="field.step"
              [value]="current[field.key] ?? ''"
              [attr.aria-label]="name() + ' ' + field.name"
              (input)="setNumber(field.key, $event)"
            />
            <span aria-hidden="true">{{ field.label }}</span>
          </label>
        }
      </div>
      @if (kmText(); as km) {
        <p class="slot-km">{{ km }}</p>
      }
    }
    @for (issue of issues(); track $index) {
      <p class="slot-issue">{{ issue }}</p>
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: 0.375rem;
      min-width: 0;
    }
    select,
    input {
      min-height: 2.75rem;
    }
    select[aria-invalid='true'] {
      border-color: var(--color-worse);
    }
    .fields {
      display: flex;
      flex-wrap: wrap;
      gap: 0.375rem;
    }
    label {
      display: inline-flex;
      align-items: center;
      gap: 0.25rem;
      color: var(--color-text-muted);
      font-size: 0.85rem;
    }
    input {
      width: 4.5rem;
    }
    p {
      margin: 0;
      font-size: 0.85rem;
    }
    .slot-km {
      color: var(--color-text-muted);
    }
    .slot-issue {
      color: var(--color-worse);
    }
  `,
})
export class SessionSlot {
  readonly session = input.required<DraftSession | null>();
  readonly km = input<number | null>(null);
  readonly issues = input<string[]>([]);
  /** e.g. "Week 3 Tuesday AM", the start of every accessible name. */
  readonly name = input.required<string>();
  readonly sessionChange = output<DraftSession | null>();

  protected readonly types = TYPES;
  protected readonly fields = computed(() => {
    const session = this.session();
    return session === null ? [] : FIELDS[session.type];
  });
  protected readonly kmText = computed(() => {
    const km = this.km();
    return km === null ? null : `${formatTwoDecimals(km)} km`;
  });

  /** A change between types keeps the values already typed; Rest empties the slot (AC5.3). */
  protected setType(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as SessionType | 'rest';
    this.sessionChange.emit(value === 'rest' ? null : { ...EMPTY, ...this.session(), type: value });
  }

  protected setNumber(key: NumberField, event: Event): void {
    const session = this.session();
    if (session === null) {
      return;
    }
    const value = (event.target as HTMLInputElement).valueAsNumber;
    this.sessionChange.emit({ ...session, [key]: Number.isNaN(value) ? null : value });
  }
}
