import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { DashboardStats, InspectionReport, ReviewStats, VideoInspectionBatch } from '../models/inspection.model';
import { API_BASE } from '../config/api.config';

export interface VideoPrep {
  startSeconds?: number | null;
  endSeconds?: number | null;
  crop?: { x: number; y: number; w: number; h: number } | null;
}

@Injectable({
  providedIn: 'root'
})
export class InspectionService {
  private baseUrl = API_BASE + '/api/inspections';

  constructor(private http: HttpClient) {}

  
  
  
  
  uploadImage(file: File, panelId: number, inspectionType: string): Observable<InspectionReport> {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('panelId', panelId.toString());
    formData.append('inspectionType', inspectionType);
    return this.http.post<InspectionReport>(`${this.baseUrl}/upload`, formData);
  }

  getImageBlob(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${id}/image`, { responseType: 'blob' });
  }

  getById(id: number): Observable<InspectionReport> {
    return this.http.get<InspectionReport>(`${this.baseUrl}/${id}`);
  }

  uploadVideo(file: File, farmId: number, inspectionType: string, prep?: VideoPrep, srt?: File | null): Observable<VideoInspectionBatch> {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('farmId', farmId.toString());
    formData.append('inspectionType', inspectionType);
    if (srt) formData.append('srt', srt);
    if (prep) {
      if (prep.startSeconds != null) formData.append('startSeconds', prep.startSeconds.toFixed(3));
      if (prep.endSeconds != null) formData.append('endSeconds', prep.endSeconds.toFixed(3));
      if (prep.crop) {
        formData.append('cropX', prep.crop.x.toFixed(5));
        formData.append('cropY', prep.crop.y.toFixed(5));
        formData.append('cropW', prep.crop.w.toFixed(5));
        formData.append('cropH', prep.crop.h.toFixed(5));
      }
    }
    return this.http.post<VideoInspectionBatch>(`${this.baseUrl}/upload-video`, formData);
  }

  getReviewQueue(farmId: number | null, mode: 'UNCERTAIN' | 'NEWEST', limit = 30): Observable<InspectionReport[]> {
    let params = new HttpParams().set('mode', mode).set('limit', String(limit));
    if (farmId !== null) params = params.set('farmId', String(farmId));
    return this.http.get<InspectionReport[]>(`${this.baseUrl}/review/queue`, { params });
  }

  getReviewStats(farmId: number | null): Observable<ReviewStats> {
    let params = new HttpParams();
    if (farmId !== null) params = params.set('farmId', String(farmId));
    return this.http.get<ReviewStats>(`${this.baseUrl}/review/stats`, { params });
  }

  sendFeedback(id: number, status: string, correctedType?: string | null): Observable<InspectionReport> {
    return this.http.put<InspectionReport>(`${this.baseUrl}/${id}/feedback`, { status, correctedType: correctedType ?? null });
  }

  exportFeedbackDataset(): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/feedback/dataset`, { responseType: 'blob' });
  }

  exportFeedbackCsv(): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/feedback/export`, { responseType: 'blob' });
  }

  getVideoBatches(farmId?: number | null): Observable<VideoInspectionBatch[]> {
    let params = new HttpParams();
    if (farmId) params = params.set('farmId', farmId);
    return this.http.get<VideoInspectionBatch[]>(`${this.baseUrl}/video-batches`, { params });
  }

  getVideoBatch(id: number): Observable<VideoInspectionBatch> {
    return this.http.get<VideoInspectionBatch>(`${this.baseUrl}/video-batches/${id}`);
  }

  getVideoBatchFrames(id: number): Observable<InspectionReport[]> {
    return this.http.get<InspectionReport[]>(`${this.baseUrl}/video-batches/${id}/frames`);
  }

  getDashboardStats(farmId?: number | null): Observable<DashboardStats> {
    let params = new HttpParams();
    if (farmId) params = params.set('farmId', farmId);
    return this.http.get<DashboardStats>(`${this.baseUrl}/stats`, { params });
  }

  getReportsHistory(farmId?: number | null): Observable<InspectionReport[]> {
    let params = new HttpParams();
    if (farmId) params = params.set('farmId', farmId);
    return this.http.get<InspectionReport[]>(`${this.baseUrl}/history`, { params });
  }
}
