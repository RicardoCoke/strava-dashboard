import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import {
  DraftDay,
  DraftSession,
  DraftWeek,
  PlanIssue,
  PlanSlot,
  WeekPreview,
} from '../../../core/api/plan-builder.models';
import { formatTwoDecimals } from '../../../shared/format/numbers';
import { DAYS } from '../plan-draft';
import { SessionSlot } from '../session-slot/session-slot';

/** One Monday-to-Sunday week of the draft, with the backend's km and split (027 R3, AC8.5; 029 R5, R6, R8). */
@Component({
  selector: 'app-week-card',
  imports: [SessionSlot],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './week-card.html',
  styleUrl: './week-card.scss',
})
export class WeekCard {
  readonly week = input.required<DraftWeek>();
  /** "Typical week", "Week 3" or "Race week"; also starts every accessible name. */
  readonly heading = input.required<string>();
  /** The previous week's heading: shows "Copy previous week" when set. */
  readonly copyFrom = input<string | null>(null);
  /** Shows the "Changed" tag and "Back to typical week". */
  readonly changed = input(false);
  readonly preview = input<WeekPreview | null>(null);
  /** This week's slot issues. */
  readonly issues = input<PlanIssue[]>([]);
  readonly weekChange = output<DraftWeek>();
  readonly copyPrevious = output<void>();
  readonly backToTypical = output<void>();
  protected readonly totals = computed(() => {
    const preview = this.preview();
    if (preview === null) {
      return null;
    }
    const km = `${formatTwoDecimals(preview.distanceKm)} km`;
    // 019 rule: no split when there are no running minutes.
    return preview.easyPercent === 0 && preview.subtPercent === 0
      ? km
      : `${km} · ${formatTwoDecimals(preview.easyPercent)}% easy · ${formatTwoDecimals(preview.subtPercent)}% subT`;
  });
  protected readonly days = computed(() => {
    const preview = this.preview();
    return this.week().days.map((day, i) => {
      const info = DAYS[i];
      const dayPreview = preview?.days[i] ?? null;
      const name = `${this.heading()} ${info.long}`;
      const slotIssues = (slot: PlanSlot) =>
        this.issues()
          .filter((issue) => issue.day === info.key && issue.slot === slot)
          .map((issue) => issue.message);
      return {
        day,
        short: info.short,
        name,
        km: dayPreview === null ? null : `${formatTwoDecimals(dayPreview.distanceKm)} km`,
        am: { km: dayPreview?.amKm ?? null, issues: slotIssues('am'), name: `${name} AM` },
        pm: { km: dayPreview?.pmKm ?? null, issues: slotIssues('pm'), name: `${name} PM` },
      };
    });
  });

  protected setNote(index: number, event: Event): void {
    this.setDay(index, { note: (event.target as HTMLInputElement).value });
  }

  protected setSlot(index: number, slot: PlanSlot, session: DraftSession | null): void {
    this.setDay(index, { [slot]: session });
  }

  private setDay(index: number, change: Partial<DraftDay>): void {
    const days = this.week().days.map((day, i) => (i === index ? { ...day, ...change } : day));
    this.weekChange.emit({ days });
  }
}
