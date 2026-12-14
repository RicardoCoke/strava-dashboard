import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/running-dashboard/dashboard-shell').then((m) => m.DashboardShell),
  },
  {
    path: 'recovery',
    loadComponent: () => import('./features/recovery/recovery-shell').then((m) => m.RecoveryShell),
  },
  {
    path: 'calendar',
    loadComponent: () => import('./features/calendar/calendar-shell').then((m) => m.CalendarShell),
  },
  {
    path: 'compare',
    loadComponent: () =>
      import('./features/workout-compare/workout-compare-shell').then((m) => m.WorkoutCompareShell),
  },
  {
    path: 'plan-builder',
    loadComponent: () =>
      import('./features/plan-builder/plan-builder-shell').then((m) => m.PlanBuilderShell),
  },
  {
    path: 'weight',
    loadComponent: () => import('./features/weight/weight-shell').then((m) => m.WeightShell),
  },
  { path: '**', redirectTo: '' },
];
