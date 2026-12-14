import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { WeightRange } from './weight.models';

@Injectable({ providedIn: 'root' })
export class WeightService {
  private readonly http = inject(HttpClient);

  /** The body is checked with `isWeightResponse` by the caller. */
  getWeight(days: WeightRange): Observable<unknown> {
    return this.http.get<unknown>('/api/weight', { params: { days } });
  }
}
