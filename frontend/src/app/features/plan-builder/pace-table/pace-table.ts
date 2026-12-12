import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DraftPace, PlanIssue } from '../../../core/api/plan-builder.models';

type PaceField = 'target' | 'min' | 'max';

/** The editable pace rows, prefilled from the current plan (027 R9). */
@Component({
  selector: 'app-pace-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (row of rows(); track row.pace.label; let i = $index) {
      <div class="pace-row">
        <span class="pace-label">{{ row.pace.label }}</span>
        @if (row.pace.isRange) {
          <input
            [value]="row.pace.min"
            placeholder="min"
            [attr.aria-label]="row.pace.label + ' pace min'"
            (input)="set(i, 'min', $event)"
          />
          <input
            [value]="row.pace.max"
            placeholder="max"
            [attr.aria-label]="row.pace.label + ' pace max'"
            (input)="set(i, 'max', $event)"
          />
        }
        <input
          [value]="row.pace.target"
          placeholder="target"
          [attr.aria-label]="row.pace.label + ' pace target'"
          (input)="set(i, 'target', $event)"
        />
        @for (message of row.issues; track $index) {
          <p class="pace-issue">{{ message }}</p>
        }
      </div>
    }
    <p class="hint">
      Easy turns Easy, Long and WU/CD minutes into km (and km into minutes). HM turns SubT reps into
      km (its target, or the middle of the range).
    </p>
  `,
  styles: `
    :host {
      display: grid;
      gap: 0.5rem;
    }
    .pace-row {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem;
    }
    .pace-label {
      min-width: 3.5rem;
      font-weight: 600;
    }
    input {
      width: 5rem;
      min-height: 2.75rem;
    }
    p {
      margin: 0;
    }
    .pace-issue {
      flex-basis: 100%;
      color: var(--color-worse);
    }
    .hint {
      color: var(--color-text-muted);
      font-size: 0.85rem;
    }
  `,
})
export class PaceTable {
  readonly paces = input.required<DraftPace[]>();
  /** Pace issues; each shows under the row whose label it names. */
  readonly issues = input<PlanIssue[]>([]);
  readonly pacesChange = output<DraftPace[]>();

  protected readonly rows = computed(() =>
    this.paces().map((pace) => ({
      pace,
      issues: this.issues()
        .filter((issue) => issue.pace?.toLowerCase() === pace.label.toLowerCase())
        .map((issue) => issue.message),
    })),
  );

  protected set(index: number, field: PaceField, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.pacesChange.emit(
      this.paces().map((pace, i) => (i === index ? { ...pace, [field]: value } : pace)),
    );
  }
}
