import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./features/dashboard/dashboard-page').then((module) => module.DashboardPage),
  },
  { path: 'events', loadComponent: () => import('./features/events/events-page').then((module) => module.EventsPage) },
  { path: 'quality', loadComponent: () => import('./features/quality/quality-page').then((module) => module.QualityPage) },
  { path: 'history', loadComponent: () => import('./features/history/history-page').then((module) => module.HistoryPage) },
  { path: 'alerts', loadComponent: () => import('./features/alerts/alerts-page').then((module) => module.AlertsPage) },
  { path: 'administration', loadComponent: () => import('./features/administration/administration-page').then((module) => module.AdministrationPage) },
  { path: '**', redirectTo: '' },
];
