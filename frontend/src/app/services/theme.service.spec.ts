import { TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute('cds-theme');
    document.documentElement.classList.remove('app-dark');
    TestBed.resetTestingModule();
  });

  it('defaults to dark and applies it to <html>', () => {
    const s = TestBed.inject(ThemeService);
    expect(s.theme).toBe('dark');
    expect(document.documentElement.getAttribute('cds-theme')).toBe('dark');
    expect(document.documentElement.classList.contains('app-dark')).toBe(true);
  });

  it('restores a stored light theme', () => {
    localStorage.setItem('axela-theme', 'light');
    const s = TestBed.inject(ThemeService);
    expect(s.theme).toBe('light');
    expect(document.documentElement.hasAttribute('cds-theme')).toBe(false);
  });

  it('toggle switches and persists', () => {
    const s = TestBed.inject(ThemeService);
    s.toggle();
    expect(s.theme).toBe('light');
    expect(localStorage.getItem('axela-theme')).toBe('light');
    s.toggle();
    expect(s.theme).toBe('dark');
    expect(document.documentElement.classList.contains('app-dark')).toBe(true);
  });

  it('ignores garbage in storage', () => {
    localStorage.setItem('axela-theme', 'purple');
    expect(TestBed.inject(ThemeService).theme).toBe('dark');
  });
});
