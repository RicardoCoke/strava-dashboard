import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter, withNavigationErrorHandler } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { App } from './app';
import { openAfresh } from './app.config';
import { routes } from './app.routes';
import { stubCharts } from './testing/dashboard-fixtures';

describe('App', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    });
    stubCharts();
  });

  it('R1 - root route shows running dashboard, not placeholder', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/');
    const element = harness.routeNativeElement as HTMLElement;
    expect(element.querySelector('h1')).toBeNull();
    expect(element.textContent).not.toContain('Hello, frontend');
    expect(element.textContent).not.toContain('Explore the Docs');
    TestBed.inject(HttpTestingController).expectOne('/api/dashboard/running');
  });

  it('023 R3 - /recovery shows the Recovery page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/recovery');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Recovery',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('032 R7 - /weight shows the Weight page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/weight');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Weight',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('036 R8 - /gym shows the Gym page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/gym');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Gym',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('031 R1 - /calendar shows the Calendar page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/calendar');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Calendar',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('025 R1 - /compare shows the Compare page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/compare');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Compare',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('027 R1 - /plan-builder shows the Plan builder page', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/plan-builder');
    expect((harness.routeNativeElement as HTMLElement).querySelector('h1')?.textContent).toBe(
      'Plan builder',
    );
    TestBed.inject(HttpTestingController).match(() => true);
  });

  it('R1 - unknown route redirects to dashboard', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/foo');
    expect(TestBed.inject(HttpTestingController).expectOne('/api/dashboard/running')).toBeTruthy();
    expect(harness.routeNativeElement).not.toBeNull();
  });

  it('021 R2 - /connect redirects to the dashboard, without a footer', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/connect');
    await fixture.whenStable();
    expect(router.url).toBe('/');
    expect((fixture.nativeElement as HTMLElement).querySelector('footer')).toBeNull();
    TestBed.inject(HttpTestingController).match('/api/dashboard/running');
  });
});

describe('a page that fails to load', () => {
  const assign = vi.fn();
  let router: Router;

  beforeEach(() => {
    assign.mockClear();
    vi.stubGlobal('location', { assign });
    const gone = () => Promise.reject(new Error('Failed to fetch dynamically imported module'));
    const pages = [
      { path: '', children: [] },
      { path: 'gone', loadComponent: gone },
    ];
    TestBed.configureTestingModule({
      providers: [provideRouter(pages, withNavigationErrorHandler(openAfresh))],
    });
    router = TestBed.inject(Router);
  });

  afterEach(() => vi.unstubAllGlobals());

  it('is opened afresh after a click in an open tab', async () => {
    await router.navigateByUrl('/');
    await expect(router.navigateByUrl('/gone')).rejects.toThrow();
    expect(assign).toHaveBeenCalledExactlyOnceWith('/gone');
  });

  it('is not opened again when it is the first page', async () => {
    await expect(router.navigateByUrl('/gone')).rejects.toThrow();
    expect(assign).not.toHaveBeenCalled();
  });
});
