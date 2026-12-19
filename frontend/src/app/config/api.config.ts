const STORAGE_KEY = 'axela-api-url';
const DEV_BACKEND_URL = 'http://localhost:8080';

/**
 * Behind Caddy/nginx (standard port 80/443, no explicit port) the API lives on the same origin under /api.
 * On `ng serve` (port 4200) or anything else the local dev backend on :8080 is used.
 */
export function defaultApiUrl(loc?: { port: string; origin: string }): string {
  if (loc && loc.port === '' && /^https?:/i.test(loc.origin)) return loc.origin;
  return DEV_BACKEND_URL;
}

/** True when running inside the installed Android/iOS app (Capacitor). */
export function isNativeApp(): boolean {
  const cap = (globalThis as any).Capacitor;
  return !!cap?.isNativePlatform?.();
}

function normalize(url: string): string {
  return url.trim().replace(/\/+$/, '');
}

/** Server address, e.g. https://axela.example.com or http://192.168.1.20:8080. Set from the login screen on phones. */
export function readApiBase(): string {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (stored) return normalize(stored);
  } catch { /* storage unavailable */ }
  return isNativeApp() ? DEV_BACKEND_URL : defaultApiUrl((globalThis as any).location);
}

export function hasCustomApiBase(): boolean {
  try {
    return !!localStorage.getItem(STORAGE_KEY);
  } catch {
    return false;
  }
}

export function saveApiBase(url: string): void {
  const clean = normalize(url);
  if (!/^https?:\/\/.+/i.test(clean)) {
    throw new Error('invalid-url');
  }
  localStorage.setItem(STORAGE_KEY, clean);
}

export function clearApiBase(): void {
  localStorage.removeItem(STORAGE_KEY);
}

/** Evaluated once at startup; changing the server reloads the app. */
export const API_BASE = readApiBase();
