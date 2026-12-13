import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class CalendarService {
  private readonly http = inject(HttpClient);

  /** Unknown until checked with `isCalendarResponse`. */
  getCalendar(weeks: number): Observable<unknown> {
    return this.http.get<unknown>('/api/calendar', { params: { weeks } });
  }
}
