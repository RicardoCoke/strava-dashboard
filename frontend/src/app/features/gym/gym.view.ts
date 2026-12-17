import { HttpErrorResponse } from '@angular/common/http';
import { GymBlock, GymResponse } from '../../core/api/gym.models';
import { stringField } from '../../core/api/json';

export type GymState =
  { kind: 'loading' } | { kind: 'error'; text?: string } | { kind: 'loaded'; data: GymResponse };

/** The page state for a failed request: the backend's codes get their own text (feature 036, AC12.3). */
export function gymStateFromError(error: unknown): GymState {
  if (!(error instanceof HttpErrorResponse)) {
    return { kind: 'error' };
  }
  const code = stringField(error.error, 'error');
  const message = stringField(error.error, 'message');
  if (error.status === 503 && code === 'gym_unavailable') {
    return { kind: 'error', text: "Couldn't read the gym workout files." };
  }
  if (error.status === 422 && code === 'gym_invalid' && message !== null) {
    return { kind: 'error', text: `A workout file has a problem: ${message}` };
  }
  return { kind: 'error' };
}

export function setsText(sets: number): string {
  return sets === 1 ? '1 set' : `${sets} sets`;
}

/** "Plyo · 8 sets", or "not counted" for a warm-up block. */
export function blockSummary(block: GymBlock): string {
  return block.sets === null ? 'not counted' : `${block.groupLabel} · ${setsText(block.sets)}`;
}
