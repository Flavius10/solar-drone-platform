import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let http: HttpTestingController;
  let service: AuthService;
  const router = { navigate: vi.fn() };

  beforeEach(() => {
    localStorage.clear();
    router.navigate.mockClear();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: Router, useValue: router }],
    });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(AuthService);
  });

  it('login stores the session and emits loggedIn$', () => {
    const seen: boolean[] = [];
    service.loggedIn$.subscribe(v => seen.push(v));

    service.login({ username: 'ana', password: 'x' } as any).subscribe();
    const req = http.expectOne('http://localhost:8080/api/auth/login');
    expect(req.request.method).toBe('POST');
    req.flush({ token: 'T', username: 'ana', role: 'ADMIN', subscriptionTier: 'PRO' });

    expect(service.getToken()).toBe('T');
    expect(service.getUsername()).toBe('ana');
    expect(service.getRole()).toBe('ADMIN');
    expect(service.getSubscriptionTier()).toBe('PRO');
    expect(service.isLoggedIn()).toBe(true);
    expect(seen).toEqual([false, true]);
  });

  it('logout clears the session and goes to /login', () => {
    localStorage.setItem('auth_token', 'T');
    localStorage.setItem('auth_role', 'ADMIN');
    service.logout();
    expect(service.isLoggedIn()).toBe(false);
    expect(service.getRole()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('text endpoints request text responses', () => {
    service.forgotPassword({ email: 'a@b.c' } as any).subscribe();
    const r = http.expectOne('http://localhost:8080/api/auth/forgot-password');
    expect(r.request.responseType).toBe('text');
    r.flush('ok');
  });

  it('is logged out with an empty storage', () => {
    expect(service.isLoggedIn()).toBe(false);
  });
});
