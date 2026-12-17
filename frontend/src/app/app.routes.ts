import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/running-dashboard/running-dashboard-page').then(
        (m) => m.RunningDashboardPage,
      ),
  },
  {
    path: 'recovery',
    loadComponent: () => import('./features/recovery/recovery-page').then((m) => m.RecoveryPage),
  },
  {
    path: 'calendar',
    loadComponent: () => import('./features/calendar/calendar-page').then((m) => m.CalendarPage),
  },
  {
    path: 'compare',
    loadComponent: () =>
      import('./features/workout-compare/workout-compare-page').then((m) => m.WorkoutComparePage),
  },
  {
    path: 'plan-builder',
    loadComponent: () =>
      import('./features/plan-builder/plan-builder-page').then((m) => m.PlanBuilderPage),
  },
  {
    path: 'weight',
    loadComponent: () => import('./features/weight/weight-page').then((m) => m.WeightPage),
  },
  {
    path: 'gym',
    loadComponent: () => import('./features/gym/gym-page').then((m) => m.GymPage),
  },
  { path: '**', redirectTo: '' },
];
