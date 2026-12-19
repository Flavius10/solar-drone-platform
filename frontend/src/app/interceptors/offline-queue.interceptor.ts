import { HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, of, throwError } from 'rxjs';
import { SKIP_SYNC_QUEUE, SyncQueueService, isQueueable } from '../services/sync-queue.service';

/** When there is no network, remember small changes (work order status, assignment, review answers) and send them later. */
export const offlineQueueInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.context.get(SKIP_SYNC_QUEUE) || !isQueueable(req.method, req.url)) {
    return next(req);
  }
  const queue = inject(SyncQueueService);

  return next(req).pipe(
    catchError(err => {
      if (err?.status === 0 && queue.enqueue({ method: req.method as 'PUT' | 'POST', url: req.url, body: req.body })) {
        const optimistic = queue.applyToCache({ method: req.method as 'PUT' | 'POST', url: req.url, body: req.body });
        return of(new HttpResponse({ status: 200, body: optimistic, url: req.url }));
      }
      return throwError(() => err);
    })
  );
};
