import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { offlineQueueInterceptor } from './offline-queue.interceptor';
import { offlineCacheInterceptor, CACHE_PREFIX } from './offline-cache.interceptor';
import { SyncQueueService, isQueueable } from '../services/sync-queue.service';

const API = 'http://localhost:8080/api';
const LIST_KEY = CACHE_PREFIX + API + '/work-orders';

describe('offline queue', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let queue: SyncQueueService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([offlineQueueInterceptor, offlineCacheInterceptor])), provideHttpClientTesting()],
    });
    localStorage.setItem(LIST_KEY, JSON.stringify([{ id: 5, status: 'OPEN', title: 'Fix' }, { id: 6, status: 'ASSIGNED', title: 'Other' }]));
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
    queue = TestBed.inject(SyncQueueService);
  });

  const offline = (url: string) => ctrl.expectOne(url).error(new ProgressEvent('error'), { status: 0 });

  it('recognises which requests may be queued', () => {
    expect(isQueueable('PUT', API + '/work-orders/5/status')).toBe(true);
    expect(isQueueable('PUT', API + '/work-orders/5/assign')).toBe(true);
    expect(isQueueable('PUT', API + '/inspections/9/feedback')).toBe(true);
    expect(isQueueable('POST', API + '/work-orders')).toBe(false);
    expect(isQueueable('DELETE', API + '/work-orders/5/status')).toBe(false);
    expect(isQueueable('PUT', 'https://other.example.com/api/work-orders/5/status')).toBe(false);
  });

  it('queues a status change made offline and answers with the updated order', () => {
    let result: any;
    http.put(API + '/work-orders/5/status', { status: 'IN_PROGRESS' }).subscribe(r => (result = r));
    offline(API + '/work-orders/5/status');

    expect(result.status).toBe('IN_PROGRESS');
    expect(result.title).toBe('Fix');
    expect(queue.pending).toBe(1);
    const cached = JSON.parse(localStorage.getItem(LIST_KEY)!);
    expect(cached[0].status).toBe('IN_PROGRESS');
    expect(cached[1].status).toBe('ASSIGNED');
  });

  it('assigning only changes the status of orders that are still open', () => {
    http.put(API + '/work-orders/5/assign', { assignedTo: 'ana' }).subscribe();
    offline(API + '/work-orders/5/assign');
    http.put(API + '/work-orders/6/assign', { assignedTo: 'bob' }).subscribe();
    offline(API + '/work-orders/6/assign');
    const cached = JSON.parse(localStorage.getItem(LIST_KEY)!);
    expect(cached[0]).toMatchObject({ assignedTo: 'ana', status: 'ASSIGNED' });
    expect(cached[1]).toMatchObject({ assignedTo: 'bob', status: 'ASSIGNED' });
    expect(queue.pending).toBe(2);
  });

  it('does not queue server errors or non-queueable requests', () => {
    let status = 0;
    http.put(API + '/work-orders/5/status', { status: 'CLOSED' }).subscribe({ error: e => (status = e.status) });
    ctrl.expectOne(API + '/work-orders/5/status').flush('no', { status: 403, statusText: 'Forbidden' });
    expect(status).toBe(403);

    let err = 0;
    http.post(API + '/work-orders', {}).subscribe({ error: e => (err = e.status) });
    offline(API + '/work-orders');
    expect(err).toBe(0);
    expect(queue.pending).toBe(0);
  });

  it('flush sends queued changes in order and empties the queue', async () => {
    queue.enqueue({ method: 'PUT', url: API + '/work-orders/5/status', body: { status: 'IN_PROGRESS' } });
    queue.enqueue({ method: 'PUT', url: API + '/work-orders/5/status', body: { status: 'RESOLVED' } });

    const done = queue.flush();
    await Promise.resolve();
    const first = ctrl.expectOne(API + '/work-orders/5/status');
    expect(first.request.body).toEqual({ status: 'IN_PROGRESS' });
    first.flush({});
    await new Promise(r => setTimeout(r));
    const second = ctrl.expectOne(API + '/work-orders/5/status');
    expect(second.request.body).toEqual({ status: 'RESOLVED' });
    second.flush({});
    await done;
    expect(queue.pending).toBe(0);
  });

  it('flush stops while still offline and keeps the changes', async () => {
    queue.enqueue({ method: 'PUT', url: API + '/work-orders/5/status', body: { status: 'RESOLVED' } });
    const done = queue.flush();
    await Promise.resolve();
    offline(API + '/work-orders/5/status');
    await done;
    expect(queue.pending).toBe(1);
    ctrl.expectNone(() => true);
  });

  it('flush drops a change the server rejects', async () => {
    queue.enqueue({ method: 'PUT', url: API + '/work-orders/5/status', body: { status: 'OPEN' } });
    const done = queue.flush();
    await Promise.resolve();
    ctrl.expectOne(API + '/work-orders/5/status').flush('Cannot go back', { status: 400, statusText: 'Bad' });
    await done;
    expect(queue.pending).toBe(0);
  });
});
