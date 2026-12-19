import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { offlineCacheInterceptor, clearOfflineCache, CACHE_PREFIX } from './offline-cache.interceptor';

const URL_ = 'http://localhost:8080/api/work-orders';

describe('offlineCacheInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([offlineCacheInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('stores successful GET responses and serves them when the network is down', () => {
    http.get(URL_).subscribe();
    ctrl.expectOne(URL_).flush([{ id: 1 }]);
    expect(localStorage.getItem(CACHE_PREFIX + URL_)).toBe('[{"id":1}]');

    let result: unknown;
    http.get(URL_).subscribe(r => (result = r));
    ctrl.expectOne(URL_).error(new ProgressEvent('error'), { status: 0 });
    expect(result).toEqual([{ id: 1 }]);
  });

  it('propagates network errors when nothing is cached', () => {
    let status = -1;
    http.get(URL_).subscribe({ error: e => (status = e.status) });
    ctrl.expectOne(URL_).error(new ProgressEvent('error'), { status: 0 });
    expect(status).toBe(0);
  });

  it('does not hide real server errors with stale data', () => {
    localStorage.setItem(CACHE_PREFIX + URL_, '[1]');
    let status = -1;
    http.get(URL_).subscribe({ error: e => (status = e.status) });
    ctrl.expectOne(URL_).flush('boom', { status: 500, statusText: 'Server' });
    expect(status).toBe(500);
  });

  it('never caches auth calls, writes or blobs', () => {
    http.get('http://localhost:8080/api/auth/users').subscribe();
    ctrl.expectOne('http://localhost:8080/api/auth/users').flush([]);
    http.post(URL_, {}).subscribe();
    ctrl.expectOne(URL_).flush({});
    http.get(URL_ + '/1/photos/0', { responseType: 'blob' }).subscribe();
    ctrl.expectOne(URL_ + '/1/photos/0').flush(new Blob(['x']));
    expect(Object.keys(localStorage).filter(k => k.startsWith(CACHE_PREFIX))).toEqual([]);
  });

  it('clearOfflineCache removes only cache entries', () => {
    localStorage.setItem(CACHE_PREFIX + 'a', '1');
    localStorage.setItem('other', '2');
    clearOfflineCache();
    expect(localStorage.getItem(CACHE_PREFIX + 'a')).toBeNull();
    expect(localStorage.getItem('other')).toBe('2');
  });
});
