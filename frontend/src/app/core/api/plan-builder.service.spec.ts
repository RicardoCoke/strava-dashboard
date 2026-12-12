import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PlanPreviewRequest } from './plan-builder.models';
import { PlanBuilderService } from './plan-builder.service';

describe('PlanBuilderService', () => {
  it('027 R12 - preview posts the draft', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const draft: PlanPreviewRequest = { raceDate: '2027-04-25', paces: [], weeks: [] };
    let body: unknown;
    TestBed.inject(PlanBuilderService)
      .preview(draft)
      .subscribe((b) => (body = b));
    const request = http.expectOne('/api/plan-builder/preview');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(draft);
    request.flush({ ok: true });
    expect(body).toEqual({ ok: true });
    http.verify();
  });
});
