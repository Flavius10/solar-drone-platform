import { Injectable } from '@angular/core';
import { HttpClient, HttpContext, HttpContextToken } from '@angular/common/http';
import { BehaviorSubject } from 'rxjs';
import { API_BASE } from '../config/api.config';
import { CACHE_PREFIX } from '../interceptors/offline-cache.interceptor';

/** Requests sent by the sync queue itself must never be queued again. */
export const SKIP_SYNC_QUEUE = new HttpContextToken<boolean>(() => false);

const STORAGE_KEY = 'axela-sync-queue';
const MAX_QUEUE = 100;

export interface QueuedChange {
  method: 'PUT' | 'POST';
  url: string;
  body: unknown;
  queuedAt: number;
}

/** Only small JSON changes that make sense to replay later (status updates, assignments, review answers). */
export function isQueueable(method: string, url: string): boolean {
  if (method !== 'PUT' && method !== 'POST') return false;
  if (!url.startsWith(API_BASE + '/api/')) return false;
  return /\/api\/work-orders\/\d+\/(status|assign)$/.test(url) || /\/api\/inspections\/\d+\/feedback$/.test(url);
}

/**
 * Keeps changes made without signal and sends them, in order, when the connection is back.
 * The change is also applied to the cached lists so the screen shows it right away.
 */
@Injectable({ providedIn: 'root' })
export class SyncQueueService {
  private pendingSubject = new BehaviorSubject<number>(this.read().length);
  pending$ = this.pendingSubject.asObservable();
  private flushing = false;

  constructor(private http: HttpClient) {
    window.addEventListener('online', () => void this.flush());
    // changes left from a previous session
    if (this.pendingSubject.value > 0 && navigator.onLine) void this.flush();
  }

  get pending(): number {
    return this.pendingSubject.value;
  }

  private read(): QueuedChange[] {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]');
    } catch {
      return [];
    }
  }

  private write(items: QueuedChange[]): void {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
    this.pendingSubject.next(items.length);
  }

  /** Returns false when the queue is full (the caller should then report the error normally). */
  enqueue(change: Omit<QueuedChange, 'queuedAt'>): boolean {
    const items = this.read();
    if (items.length >= MAX_QUEUE) return false;
    items.push({ ...change, queuedAt: Date.now() });
    this.write(items);
    this.applyToCache(change);
    return true;
  }

  clear(): void {
    this.write([]);
  }

  /** Optimistic update of cached work order lists / the response the page expects. */
  applyToCache(change: Omit<QueuedChange, 'queuedAt'>): unknown {
    const wo = /\/api\/work-orders\/(\d+)\/(status|assign)$/.exec(change.url);
    if (!wo) return change.body;
    const id = Number(wo[1]);
    const patch: Record<string, unknown> = wo[2] === 'status'
      ? { status: (change.body as any)?.status }
      : { assignedTo: (change.body as any)?.assignedTo, status: 'ASSIGNED' };

    let merged: unknown = { id, ...patch };
    try {
      for (const key of Object.keys(localStorage)) {
        if (!key.startsWith(CACHE_PREFIX + API_BASE + '/api/work-orders')) continue;
        const data = JSON.parse(localStorage.getItem(key) ?? 'null');
        if (Array.isArray(data)) {
          const idx = data.findIndex((w: any) => w?.id === id);
          if (idx >= 0) {
            // an order that is already further along keeps its status when only assigning
            if (wo[2] === 'assign' && data[idx].status !== 'OPEN') delete patch['status'];
            data[idx] = { ...data[idx], ...patch };
            merged = data[idx];
            localStorage.setItem(key, JSON.stringify(data));
          }
        }
      }
    } catch { /* cache unavailable: the optimistic body is enough */ }
    return merged;
  }

  /** Sends the queued changes in order. Stops at the first network failure; drops changes the server rejects. */
  async flush(): Promise<void> {
    if (this.flushing) return;
    this.flushing = true;
    try {
      let items = this.read();
      while (items.length > 0) {
        const change = items[0];
        try {
          await new Promise<void>((resolve, reject) => {
            this.http.request(change.method, change.url, {
              body: change.body,
              context: new HttpContext().set(SKIP_SYNC_QUEUE, true),
            }).subscribe({ next: () => resolve(), error: err => reject(err) });
          });
        } catch (err: any) {
          if (err?.status === 0 || err?.status === 401) break;   // still offline / signed out: try again later
          // rejected by the server (e.g. already closed): drop it, it will never succeed
        }
        items = items.slice(1);
        this.write(items);
      }
    } finally {
      this.flushing = false;
    }
  }
}
