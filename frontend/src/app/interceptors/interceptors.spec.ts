import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { authInterceptor } from './auth.interceptor';
import { errorInterceptor } from './error.interceptor';
import { AuthService } from '../services/auth.service';

describe('http interceptors', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  const auth = { getToken: vi.fn(), logout: vi.fn() };

  beforeEach(() => {
    auth.getToken.mockReset();
    auth.logout.mockReset();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: auth },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('adds the bearer token when logged in', () => {
    auth.getToken.mockReturnValue('abc');
    http.get('/api/x').subscribe();
    const req = ctrl.expectOne('/api/x');
    expect(req.request.headers.get('Authorization')).toBe('Bearer abc');
    req.flush({});
  });

  it('sends no Authorization header without a token', () => {
    auth.getToken.mockReturnValue(null);
    http.get('/api/x').subscribe();
    const req = ctrl.expectOne('/api/x');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('logs out on 401 for normal requests', () => {
    http.get('/api/data').subscribe({ error: () => {} });
    ctrl.expectOne('/api/data').flush('no', { status: 401, statusText: 'Unauthorized' });
    expect(auth.logout).toHaveBeenCalled();
  });

  it('does not log out when the login request itself fails', () => {
    http.post('/api/auth/login', {}).subscribe({ error: () => {} });
    ctrl.expectOne('/api/auth/login').flush('bad', { status: 401, statusText: 'Unauthorized' });
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('does not log out on other errors but still propagates them', () => {
    let status = 0;
    http.get('/api/data').subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne('/api/data').flush('x', { status: 500, statusText: 'Server' });
    expect(status).toBe(500);
    expect(auth.logout).not.toHaveBeenCalled();
  });
});
