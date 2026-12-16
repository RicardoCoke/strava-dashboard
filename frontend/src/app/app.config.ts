import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { NavigationError, provideRouter, withNavigationErrorHandler } from '@angular/router';
import { provideEchartsCore } from 'ngx-echarts';
import { routes } from './app.routes';
import { personInterceptor } from './core/interceptors/person.interceptor';

/**
 * A release replaces the page files, so a tab opened before it can't load the next page: open that address afresh. Not
 * when the first page fails, because then the tab would reload forever.
 */
export function openAfresh(error: NavigationError): void {
  if (error.id > 1) {
    location.assign(error.url);
  }
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withNavigationErrorHandler(openAfresh)),
    provideHttpClient(withInterceptors([personInterceptor]), withXsrfConfiguration({})),
    // ECharts loads lazily, so it stays out of the initial bundle.
    provideEchartsCore({
      echarts: () => import('./shared/chart/echarts-setup').then((m) => m.echarts),
    }),
  ],
};
