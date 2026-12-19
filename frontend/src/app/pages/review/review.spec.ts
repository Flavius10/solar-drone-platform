import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { Review } from './review';
import { FarmContextService } from '../../services/farm-context.service';
import { InspectionReport, ReviewStats } from '../../models/inspection.model';

const API = 'http://localhost:8080/api/inspections';

const item = (id: number, conf: number): InspectionReport => ({
  id, inspectionDate: '2026-12-01', fileName: `f${id}.jpg`, status: 'DEFECT', defectType: 'HOTSPOT',
  confidenceScore: conf, estimatedRepairCost: 10, inspectionType: 'RGB', detectionBoxes: '10,10,50,50,0.5',
});

const STATS: ReviewStats = { pending: 3, reviewed: 4, correct: 3, wrong: 1, precisionPercent: 75,
  byType: [{ defectType: 'HOTSPOT', correct: 3, wrong: 1, precisionPercent: 75 }] };

describe('Review', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [Review],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    (URL as any).createObjectURL ??= () => 'blob:test';
    (URL as any).revokeObjectURL ??= () => {};
  });

  function start(items: InspectionReport[] = [item(1, 0.55), item(2, 0.6), item(3, 0.7), item(4, 0.8)]) {
    const fixture = TestBed.createComponent(Review);
    TestBed.inject(FarmContextService).setSelectedFarmId(1);
    fixture.detectChanges();
    http.expectOne(r => r.url === API + '/review/queue').flush(items);
    http.expectOne(r => r.url === API + '/review/stats').flush(STATS);
    http.match(r => r.url.endsWith('/image')).forEach(r => r.flush(new Blob(['x'])));
    fixture.detectChanges();
    return fixture;
  }

  function press(key: string) {
    window.dispatchEvent(new KeyboardEvent('keydown', { key }));
  }

  it('loads the queue for the farm in the chosen mode and shows the first detection', () => {
    const c = start().componentInstance;
    expect(c.current?.id).toBe(1);
    expect(c.queue.length).toBe(4);
    expect(c.stats?.precisionPercent).toBe(75);
  });

  it('C marks the detection correct and moves to the next one', () => {
    const c = start().componentInstance;
    press('c');
    const req = http.expectOne(API + '/1/feedback');
    expect(req.request.body).toEqual({ status: 'CORRECT', correctedType: null });
    req.flush({});
    http.match(r => r.url === API + '/review/stats').forEach(r => r.flush(STATS));
    http.match(r => r.url.endsWith('/image')).forEach(r => r.flush(new Blob(['x'])));
    expect(c.current?.id).toBe(2);
    expect(c.doneThisSession).toBe(1);
  });

  it('W then a number picks the real type; 0 means no defect', () => {
    const c = start().componentInstance;
    press('w');
    expect(c.choosingType).toBe(true);
    press('2');   // HOTSPOT is the second class
    const req = http.expectOne(API + '/1/feedback');
    expect(req.request.body).toEqual({ status: 'WRONG', correctedType: 'HOTSPOT' });
    req.flush({});
    http.match(() => true).forEach(r => { if (r.request.url.endsWith('/stats')) r.flush(STATS); else if (r.request.url.endsWith('/image')) r.flush(new Blob(['x'])); });

    press('w');
    press('0');
    expect(http.expectOne(API + '/2/feedback').request.body).toEqual({ status: 'WRONG', correctedType: 'NONE' });
  });

  it('Escape leaves the type picker without sending anything', () => {
    const c = start().componentInstance;
    press('w');
    press('Escape');
    expect(c.choosingType).toBe(false);
    http.expectNone(API + '/1/feedback');
  });

  it('S skips by moving the detection to the back of the queue', () => {
    const c = start().componentInstance;
    press('s');
    expect(c.current?.id).toBe(2);
    expect(c.queue[c.queue.length - 1].id).toBe(1);
    http.match(r => r.url.endsWith('/image')).forEach(r => r.flush(new Blob(['x'])));
  });

  it('refills the queue when it runs low', () => {
    start([item(1, 0.55), item(2, 0.6)]);
    press('c');
    http.expectOne(API + '/1/feedback').flush({});
    // one item left (< 3) -> a refill request is made
    expect(http.match(r => r.url === API + '/review/queue').length).toBe(1);
    http.match(() => true);
  });

  it('switching mode reloads the queue', () => {
    const c = start().componentInstance;
    c.setMode('NEWEST');
    const req = http.expectOne(r => r.url === API + '/review/queue');
    expect(req.request.params.get('mode')).toBe('NEWEST');
    expect(c.queue).toEqual([]);
    req.flush([item(9, 0.5)]);
    http.match(r => r.url.endsWith('/image')).forEach(r => r.flush(new Blob(['x'])));
  });

  it('shows an empty state when nothing is left', () => {
    const fixture = start([]);
    expect(fixture.componentInstance.current).toBeNull();
    expect(fixture.nativeElement.querySelector('.empty')).not.toBeNull();
  });

  it('ignores shortcuts typed into form fields', () => {
    const fixture = start();
    const input = document.createElement('input');
    document.body.appendChild(input);
    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'c', bubbles: true }));
    http.expectNone(API + '/1/feedback');
    input.remove();
    expect(fixture.componentInstance.doneThisSession).toBe(0);
  });
});
