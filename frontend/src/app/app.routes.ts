import { Routes } from '@angular/router';
import { signedIn } from './core/auth';
import { Login } from './pages/login';

export const routes: Routes = [
  // The first screen most visitors see ships with the app, so it needs no second request.
  { path: 'login', title: 'Sign in · Helpdesk', component: Login },
  {
    path: '',
    canActivate: [signedIn],
    children: [
      {
        path: '',
        title: 'Dashboard · Helpdesk',
        loadComponent: () => import('./pages/dashboard').then((m) => m.Dashboard),
      },
      {
        path: 'tickets',
        title: 'Queue · Helpdesk',
        loadComponent: () => import('./pages/queue').then((m) => m.QueuePage),
      },
      {
        path: 'tickets/new',
        title: 'New ticket · Helpdesk',
        loadComponent: () => import('./pages/new-ticket').then((m) => m.NewTicket),
      },
      {
        path: 'tickets/:id',
        title: 'Ticket · Helpdesk',
        loadComponent: () => import('./pages/ticket').then((m) => m.TicketPage),
      },
      {
        path: 'sla',
        title: 'SLA targets · Helpdesk',
        loadComponent: () => import('./pages/policies').then((m) => m.Policies),
      },
    ],
  },
  {
    path: 'follow/:token',
    title: 'Your ticket · Helpdesk',
    loadComponent: () => import('./pages/follow').then((m) => m.FollowPage),
  },
  {
    path: 'rate/:token',
    title: 'Rate our help · Helpdesk',
    loadComponent: () => import('./pages/rate').then((m) => m.RatePage),
  },
  {
    path: '**',
    title: 'Not found · Helpdesk',
    loadComponent: () => import('./pages/not-found').then((m) => m.NotFound),
  },
];
