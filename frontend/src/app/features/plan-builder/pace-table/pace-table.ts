import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DraftPace, PlanIssue } from '../../../core/api/plan-builder.models';

type PaceField = 'target' | 'min' | 'max';

/** The editable pace rows, prefilled from the current plan, under Min / Target / Max headings (027 R9, 029 R1). */
@Component({
  selector: 'app-pace-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="explain">
      Min is the fastest end of the range, Max the slowest. Easy has only a target.
    </p>
    <div class="pace-head" aria-hidden="true">
      <span></span>
      <span>Min</span>
      <span>Target</span>
      <span>Max</span>
    </div>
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
        }
        <input
          class="target"
          [value]="row.pace.target"
          placeholder="target"
          [attr.aria-label]="row.pace.label + ' pace target'"
          (input)="set(i, 'target', $event)"
        />
        @if (row.pace.isRange) {
          <input
            [value]="row.pace.max"
            placeholder="max"
            [attr.aria-label]="row.pace.label + ' pace max'"
            (input)="set(i, 'max', $event)"
          />
        }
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
    /* One column template for the headings and every row, so each input sits under its heading. */
    .pace-head,
    .pace-row {
      display: grid;
      grid-template-columns: 4rem repeat(3, minmax(0, 5rem));
      align-items: center;
      gap: 0.5rem;
      /* Lets the input columns shrink below 5rem on a phone instead of overflowing the card. */
      min-width: 0;
    }
    .pace-head {
      color: var(--color-text-muted);
      font-size: 0.85rem;
    }
    .pace-label {
      font-weight: 600;
      overflow-wrap: anywhere;
    }
    input {
      box-sizing: border-box;
      width: 100%;
      min-height: 2.75rem;
    }
    .target {
      grid-column: 3;
    }
    p {
      margin: 0;
    }
    .pace-issue {
      grid-column: 1 / -1;
      color: var(--color-worse);
    }
    .explain,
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
