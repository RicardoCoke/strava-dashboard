import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PlanPreviewRequest } from './plan-builder.models';

@Injectable({ providedIn: 'root' })
export class PlanBuilderService {
  private readonly http = inject(HttpClient);

  /** The body is checked with `isPlanPreviewResponse` by the caller. */
  preview(request: PlanPreviewRequest): Observable<unknown> {
    return this.http.post<unknown>('/api/plan-builder/preview', request);
  }
}
