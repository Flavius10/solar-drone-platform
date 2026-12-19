import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { defaultApiUrl, readApiBase, saveApiBase, clearApiBase, hasCustomApiBase, isNativeApp } from './api.config';

describe('api.config', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => delete (globalThis as any).Capacitor);

  it('defaults to the local backend', () => {
    expect(readApiBase()).toBe('http://localhost:8080');
    expect(hasCustomApiBase()).toBe(false);
  });

  it('uses the same origin when served on a standard port (Docker/Caddy)', () => {
    expect(defaultApiUrl({ port: '', origin: 'https://axela.example.com' })).toBe('https://axela.example.com');
    expect(defaultApiUrl({ port: '', origin: 'http://localhost' })).toBe('http://localhost');
    expect(defaultApiUrl({ port: '4200', origin: 'http://localhost:4200' })).toBe('http://localhost:8080');
    expect(defaultApiUrl(undefined)).toBe('http://localhost:8080');
  });

  it('saves a server address and strips trailing slashes', () => {
    saveApiBase('  https://axela.example.com/// ');
    expect(readApiBase()).toBe('https://axela.example.com');
    expect(hasCustomApiBase()).toBe(true);
  });

  it('rejects addresses without http(s)', () => {
    expect(() => saveApiBase('axela.example.com')).toThrow();
    expect(() => saveApiBase('')).toThrow();
  });

  it('clear goes back to the default', () => {
    saveApiBase('http://192.168.1.20:8080');
    clearApiBase();
    expect(readApiBase()).toBe('http://localhost:8080');
  });

  it('detects the native app through Capacitor', () => {
    expect(isNativeApp()).toBe(false);
    (globalThis as any).Capacitor = { isNativePlatform: () => true };
    expect(isNativeApp()).toBe(true);
  });
});
