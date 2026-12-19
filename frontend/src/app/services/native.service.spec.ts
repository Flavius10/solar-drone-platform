import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { NativeService } from './native.service';

describe('NativeService in a normal browser', () => {
  let service: NativeService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    service = TestBed.inject(NativeService);
    http = TestBed.inject(HttpTestingController);
  });

  it('is not native and camera/push are no-ops', async () => {
    expect(service.isNative).toBe(false);
    expect(await service.takePhoto()).toBeNull();
    await service.startPush();
    http.expectNone(() => true);
  });

  it('follows the browser online/offline events', () => {
    const seen: boolean[] = [];
    service.online$.subscribe(v => seen.push(v));
    window.dispatchEvent(new Event('offline'));
    window.dispatchEvent(new Event('online'));
    expect(seen.slice(-2)).toEqual([false, true]);
    expect(service.online).toBe(true);
  });

  it('stopPush forgets the token on the server only if there is one', () => {
    service.stopPush();
    http.expectNone(() => true);

    localStorage.setItem('axela-push-token', 'tok123');
    service.stopPush();
    const req = http.expectOne(r => r.url.endsWith('/api/devices'));
    expect(req.request.method).toBe('DELETE');
    expect(req.request.params.get('token')).toBe('tok123');
    expect(localStorage.getItem('axela-push-token')).toBeNull();
  });
});
