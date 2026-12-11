import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { HistoryRange, SickAnswer } from './rings.models';

@Injectable({ providedIn: 'root' })
export class RingsService {
  private readonly http = inject(HttpClient);

  /** The body is checked with `isRingsResponse` by the caller. */
  getRings(): Observable<unknown> {
    return this.http.get<unknown>('/api/rings');
  }

  /** The body is checked with `isRingsHistoryResponse` by the caller. */
  getHistory(days: HistoryRange): Observable<unknown> {
    return this.http.get<unknown>('/api/rings/history', { params: { days } });
  }

  /** 204 when saved, 409 when that day isn't being asked about (any more). */
  answerSick(date: string, answer: SickAnswer): Observable<unknown> {
    return this.http.post<unknown>('/api/rings/sick-days', { date, answer });
  }
}
