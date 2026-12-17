import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class GymService {
  private readonly http = inject(HttpClient);

  /** The body is checked with `isGymResponse` by the caller. */
  getGym(): Observable<unknown> {
    return this.http.get<unknown>('/api/gym');
  }
}
