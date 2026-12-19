import { HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { of, tap, catchError, throwError } from 'rxjs';
import { API_BASE } from '../config/api.config';

export const CACHE_PREFIX = 'axela-cache:';
const MAX_ENTRY_CHARS = 400_000;

function cacheable(url: string): boolean {
  if (!url.startsWith(API_BASE + '/api/')) return false;
  return !/\/api\/(auth|devices|notifications\/stream|system)\b/.test(url);
}

export function clearOfflineCache(): void {
  try {
    for (const key of Object.keys(localStorage)) {
      if (key.startsWith(CACHE_PREFIX)) localStorage.removeItem(key);
    }
  } catch { /* storage unavailable */ }
}

/**
 * Keeps the last successful JSON GET responses so the phone app still shows
 * work orders, the map and reports when there is no signal (read-only).
 */
export const offlineCacheInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.method !== 'GET' || req.responseType !== 'json' || !cacheable(req.urlWithParams)) {
    return next(req);
  }
  const key = CACHE_PREFIX + req.urlWithParams;

  return next(req).pipe(
    tap(event => {
      if (event instanceof HttpResponse && event.status === 200) {
        try {
          const text = JSON.stringify(event.body);
          if (text.length <= MAX_ENTRY_CHARS) localStorage.setItem(key, text);
        } catch { /* quota exceeded: skip */ }
      }
    }),
    catchError(err => {
      if (err?.status === 0) {   // network error, not an HTTP error
        const stored = localStorage.getItem(key);
        if (stored) {
          return of(new HttpResponse({ status: 200, body: JSON.parse(stored), url: req.url, headers: undefined }));
        }
      }
      return throwError(() => err);
    })
  );
};
