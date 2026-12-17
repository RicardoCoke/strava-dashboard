import { HttpErrorResponse } from '@angular/common/http';
import { gymBlock } from '../../testing/gym-fixtures';
import { blockSummary, gymStateFromError, setsText } from './gym.view';

function httpError(status: number, error: unknown): HttpErrorResponse {
  return new HttpErrorResponse({ status, error });
}

describe('gym view', () => {
  it('R10 - sets text singular and plural', () => {
    expect(setsText(0)).toBe('0 sets');
    expect(setsText(1)).toBe('1 set');
    expect(setsText(25)).toBe('25 sets');
  });

  it('R11 - block summary text', () => {
    expect(blockSummary(gymBlock())).toBe('Plyo · 3 sets');
    expect(blockSummary(gymBlock({ groupLabel: 'Legs + Calf', sets: 1 }))).toBe(
      'Legs + Calf · 1 set',
    );
    expect(blockSummary(gymBlock({ groupLabel: null, sets: null }))).toBe('not counted');
  });

  it('R12 - error texts for 503, 422 and others', () => {
    expect(gymStateFromError(httpError(503, { error: 'gym_unavailable', message: 'x' }))).toEqual({
      kind: 'error',
      text: "Couldn't read the gym workout files.",
    });
    expect(
      gymStateFromError(httpError(422, { error: 'gym_invalid', message: 'a.csv: no exercises' })),
    ).toEqual({ kind: 'error', text: 'A workout file has a problem: a.csv: no exercises' });
    expect(gymStateFromError(httpError(422, { error: 'gym_invalid' }))).toEqual({ kind: 'error' });
    expect(gymStateFromError(httpError(404, { error: 'person_not_configured' }))).toEqual({
      kind: 'error',
    });
    expect(gymStateFromError(new Error('x'))).toEqual({ kind: 'error' });
  });
});
