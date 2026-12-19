import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { InspectionService } from './inspection.service';
import { FarmService } from './farm.service';
import { PriorityService } from './priority.service';
import { QuoteService } from './quote.service';
import { WorkOrderService } from './work-order.service';

const API = 'http://localhost:8080/api';

describe('HTTP services', () => {
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
  });

  describe('InspectionService', () => {
    it('uploadVideo sends trim, crop and the optional SRT file', () => {
      const s = TestBed.inject(InspectionService);
      const video = new File(['v'], 'a.mp4');
      const srt = new File(['s'], 'a.srt');
      s.uploadVideo(video, 4, 'RGB', { startSeconds: 1.5, endSeconds: 9, crop: { x: 0.1, y: 0.2, w: 0.5, h: 0.6 } } as any, srt).subscribe();

      const req = ctrl.expectOne(`${API}/inspections/upload-video`);
      const body = req.request.body as FormData;
      expect(body.get('farmId')).toBe('4');
      expect(body.get('inspectionType')).toBe('RGB');
      expect(body.get('startSeconds')).toBe('1.500');
      expect(body.get('endSeconds')).toBe('9.000');
      expect(body.get('cropW')).toBe('0.50000');
      expect(body.get('srt')).toBe(srt);
      req.flush({});
    });

    it('uploadVideo without prep sends only the basics', () => {
      const s = TestBed.inject(InspectionService);
      s.uploadVideo(new File(['v'], 'a.mp4'), 1, 'THERMAL').subscribe();
      const body = ctrl.expectOne(`${API}/inspections/upload-video`).request.body as FormData;
      expect(body.has('startSeconds')).toBe(false);
      expect(body.has('cropX')).toBe(false);
      expect(body.has('srt')).toBe(false);
    });

    it('feedback and exports use the right endpoints', () => {
      const s = TestBed.inject(InspectionService);
      s.sendFeedback(7, 'WRONG', 'CRACK').subscribe();
      const f = ctrl.expectOne(`${API}/inspections/7/feedback`);
      expect(f.request.method).toBe('PUT');
      expect(f.request.body).toEqual({ status: 'WRONG', correctedType: 'CRACK' });
      f.flush({});

      s.sendFeedback(8, 'CORRECT').subscribe();
      expect(ctrl.expectOne(`${API}/inspections/8/feedback`).request.body).toEqual({ status: 'CORRECT', correctedType: null });

      s.exportFeedbackDataset().subscribe();
      expect(ctrl.expectOne(`${API}/inspections/feedback/dataset`).request.responseType).toBe('blob');
      s.exportFeedbackCsv().subscribe();
      expect(ctrl.expectOne(`${API}/inspections/feedback/export`).request.responseType).toBe('blob');
    });

    it('history sends farmId only when set', () => {
      const s = TestBed.inject(InspectionService);
      s.getReportsHistory(3).subscribe();
      expect(ctrl.expectOne(r => r.url === `${API}/inspections/history`).request.params.get('farmId')).toBe('3');
      s.getReportsHistory(null).subscribe();
      expect(ctrl.expectOne(r => r.url === `${API}/inspections/history`).request.params.has('farmId')).toBe(false);
    });
  });

  describe('FarmService', () => {
    it('georeference endpoints', () => {
      const s = TestBed.inject(FarmService);
      s.getGeoreference(2).subscribe();
      expect(ctrl.expectOne(`${API}/farms/2/georeference`).request.method).toBe('GET');
      const g = { originLat: 1, originLon: 2, bearingDeg: 0, rowSpacingM: 5, colSpacingM: 3, panelsWithCoordinates: null, panelsTotal: null };
      s.saveGeoreference(2, g).subscribe();
      const put = ctrl.expectOne(`${API}/farms/2/georeference`);
      expect(put.request.method).toBe('PUT');
      expect(put.request.body).toEqual(g);
      s.applyGeoreference(2).subscribe();
      expect(ctrl.expectOne(`${API}/farms/2/georeference/apply`).request.method).toBe('POST');
    });

    it('geojson download is a blob', () => {
      TestBed.inject(FarmService).getDefectsGeoJson(2).subscribe();
      expect(ctrl.expectOne(`${API}/farms/2/defects.geojson`).request.responseType).toBe('blob');
    });
  });

  describe('PriorityService', () => {
    it('adds farmId only when not null', () => {
      const s = TestBed.inject(PriorityService);
      s.getPriorities(5).subscribe();
      expect(ctrl.expectOne(r => r.url === `${API}/priorities`).request.params.get('farmId')).toBe('5');
      s.getPriorities(null).subscribe();
      expect(ctrl.expectOne(r => r.url === `${API}/priorities`).request.params.has('farmId')).toBe(false);
    });
  });

  describe('QuoteService', () => {
    it('create, addOffer, deleteOffer and public endpoints', () => {
      const s = TestBed.inject(QuoteService);
      s.create(1, 'desc', [{ name: 'A', email: 'a@a.a' } as any]).subscribe();
      expect(ctrl.expectOne(`${API}/quotes`).request.body.panelId).toBe(1);

      s.addOffer(9, 'Firma', 'f@f.f', 250, 'n').subscribe();
      const o = ctrl.expectOne(`${API}/quotes/9/offers`);
      expect(o.request.body).toEqual({ companyName: 'Firma', companyEmail: 'f@f.f', amount: 250, notes: 'n' });

      s.deleteOffer(4).subscribe();
      expect(ctrl.expectOne(`${API}/quotes/offers/4`).request.method).toBe('DELETE');

      s.getPublic('tok').subscribe();
      expect(ctrl.expectOne(`${API}/public/quotes/tok`).request.method).toBe('GET');
      s.submitPublic('tok', 100, 'x').subscribe();
      const p = ctrl.expectOne(`${API}/public/quotes/tok`);
      expect(p.request.method).toBe('POST');
      expect(p.request.body).toEqual({ amount: 100, notes: 'x' });
    });
  });

  describe('WorkOrderService', () => {
    it('photo upload uses multipart and download is a blob', () => {
      const s = TestBed.inject(WorkOrderService);
      const file = new File(['x'], 'p.jpg');
      s.addPhoto(3, file).subscribe();
      const up = ctrl.expectOne(`${API}/work-orders/3/photos`);
      expect((up.request.body as FormData).get('file')).toBe(file);

      s.getPhotoBlob(3, 1).subscribe();
      const dl = ctrl.expectOne(`${API}/work-orders/3/photos/1`);
      expect(dl.request.responseType).toBe('blob');
    });

    it('lists by panel', () => {
      TestBed.inject(WorkOrderService).getByPanel(8).subscribe();
      expect(ctrl.expectOne(`${API}/work-orders/panel/8`).request.method).toBe('GET');
    });
  });
});
