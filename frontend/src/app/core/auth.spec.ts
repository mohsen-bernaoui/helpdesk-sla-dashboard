import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Auth, authInterceptor } from './auth';
import { Live } from './live';

describe('authInterceptor', () => {
  let http: HttpClient;
  let server: HttpTestingController;

  beforeEach(() => {
    sessionStorage.setItem(
      'helpdesk.session',
      JSON.stringify({
        token: 'abc',
        expiresAt: new Date(Date.now() + 60_000).toISOString(),
        user: { role: 'AGENT' },
      }),
    );
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: Live, useValue: { connect: () => {}, disconnect: () => {} } },
      ],
    });
    http = TestBed.inject(HttpClient);
    server = TestBed.inject(HttpTestingController);
  });

  afterEach(() => sessionStorage.clear());

  it('sends the token to our API', () => {
    http.get('/api/me').subscribe();
    expect(server.expectOne('/api/me').request.headers.get('Authorization')).toBe('Bearer abc');
  });

  it('never sends the token anywhere else', () => {
    http.get('https://example.com/api/me').subscribe();
    expect(
      server.expectOne('https://example.com/api/me').request.headers.has('Authorization'),
    ).toBe(false);
  });

  it('signs out when the server rejects the token', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    http.get('/api/me').subscribe({ error: () => {} });

    server.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(TestBed.inject(Auth).user()).toBeNull();
    expect(sessionStorage.getItem('helpdesk.session')).toBeNull();
    expect(navigate).toHaveBeenCalled();
  });
});
