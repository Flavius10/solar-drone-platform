import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { authGuard, notTechnicianGuard } from './auth.guard';
import { AuthService } from '../services/auth.service';

describe('guards', () => {
  let auth: { isLoggedIn: ReturnType<typeof vi.fn>; getRole: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    auth = { isLoggedIn: vi.fn(), getRole: vi.fn() };
    router = { navigate: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    });
  });

  const run = (guard: any) => TestBed.runInInjectionContext(() => guard({} as any, {} as any));

  it('authGuard lets logged-in users through', () => {
    auth.isLoggedIn.mockReturnValue(true);
    expect(run(authGuard)).toBe(true);
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('authGuard redirects anonymous users to /login', () => {
    auth.isLoggedIn.mockReturnValue(false);
    expect(run(authGuard)).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('notTechnicianGuard sends technicians to work orders', () => {
    auth.isLoggedIn.mockReturnValue(true);
    auth.getRole.mockReturnValue('TECHNICIAN');
    expect(run(notTechnicianGuard)).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/work-orders']);
  });

  it('notTechnicianGuard allows operators and admins', () => {
    auth.isLoggedIn.mockReturnValue(true);
    for (const role of ['ADMIN', 'OPERATOR', 'VIEWER']) {
      auth.getRole.mockReturnValue(role);
      expect(run(notTechnicianGuard)).toBe(true);
    }
  });

  it('notTechnicianGuard redirects anonymous users to /login', () => {
    auth.isLoggedIn.mockReturnValue(false);
    expect(run(notTechnicianGuard)).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });
});
