import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, tap, throwError } from 'rxjs';
import { Live } from './live';
import { Me, Session } from './models';

const STORAGE_KEY = 'helpdesk.session';

@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly live = inject(Live);
  private readonly session = signal<Session | null>(restore());
  private expiry: ReturnType<typeof setTimeout> | undefined;

  readonly user = computed(() => this.session()?.user ?? null);
  readonly token = computed(() => this.session()?.token ?? null);
  readonly isSupervisor = computed(() => this.user()?.role === 'SUPERVISOR');

  constructor() {
    const session = this.session();
    if (session) this.start(session);
  }

  signIn(username: string, password: string) {
    return this.http.post<Session>('/api/auth/login', { username, password }).pipe(
      tap((session) => {
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
        this.session.set(session);
        this.start(session);
      }),
      map((session) => session.user),
    );
  }

  signOut(returnUrl?: string, reason?: 'expired'): void {
    clearTimeout(this.expiry);
    sessionStorage.removeItem(STORAGE_KEY);
    this.session.set(null);
    this.live.disconnect();
    void this.router.navigate(['/login'], { queryParams: { returnUrl, reason } });
  }

  setAvailable(available: boolean) {
    return this.http.put<Me>('/api/me/availability', { available }).pipe(
      tap((user) => {
        const session = this.session();
        if (!session) return;
        const next = { ...session, user };
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next));
        this.session.set(next);
      }),
    );
  }

  private start(session: Session): void {
    clearTimeout(this.expiry);
    // End the session, and its live connection, when the token does.
    this.expiry = setTimeout(
      () => this.signOut(this.router.url, 'expired'),
      Date.parse(session.expiresAt) - Date.now(),
    );
    this.live.connect(session.token);
  }
}

function restore(): Session | null {
  try {
    const session: Session = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null');
    return session && Date.parse(session.expiresAt) > Date.now() ? session : null;
  } catch {
    return null;
  }
}

/** Sends the token to our own API only. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  // Open endpoints get no token: an expired one would be refused even there.
  const open =
    request.url === '/api/auth/login' ||
    request.url === '/api/auth/demo' ||
    request.url.startsWith('/api/public/');
  if (!request.url.startsWith('/api/') || open) {
    return next(request);
  }
  const auth = inject(Auth);
  const router = inject(Router);
  return next(request.clone({ setHeaders: { Authorization: `Bearer ${auth.token()}` } })).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401) auth.signOut(router.url, 'expired');
      return throwError(() => error);
    }),
  );
};

export const signedIn: CanActivateFn = (_route, state) =>
  inject(Auth).user()
    ? true
    : inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
