import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Forecast, FarmHealth, FlightParams, FlightPlan, MaintenancePlan, RowAlert } from '../models/insights.model';
import { Georeference, Farm, CreateFarmRequest, FarmDefaultsRequest, FarmNotificationSettingsRequest, FarmPricingSettingsRequest, FarmBrandingSettingsRequest } from '../models/farm.model';
import { UserSummary } from '../models/auth.model';
import { WeatherOutlook } from '../models/weather.model';
import { Contractor } from '../models/contractor.model';
import { API_BASE } from '../config/api.config';

@Injectable({
  providedIn: 'root'
})
export class FarmService {
  private baseUrl = API_BASE + '/api/farms';

  constructor(private http: HttpClient) {}

  getAll(): Observable<Farm[]> {
    return this.http.get<Farm[]>(this.baseUrl);
  }

  create(request: CreateFarmRequest): Observable<Farm> {
    return this.http.post<Farm>(this.baseUrl, request);
  }

  updateDefaults(farmId: number, request: FarmDefaultsRequest): Observable<Farm> {
    return this.http.put<Farm>(`${this.baseUrl}/${farmId}/defaults`, request);
  }

  updateNotificationSettings(farmId: number, request: FarmNotificationSettingsRequest): Observable<Farm> {
    return this.http.put<Farm>(`${this.baseUrl}/${farmId}/notification-settings`, request);
  }

  getRowAlerts(farmId: number): Observable<RowAlert[]> {
    return this.http.get<RowAlert[]>(`${this.baseUrl}/${farmId}/row-alerts`);
  }

  getMaintenancePlan(farmId: number): Observable<MaintenancePlan> {
    return this.http.get<MaintenancePlan>(`${this.baseUrl}/${farmId}/maintenance-plan`);
  }

  getForecast(farmId: number): Observable<Forecast> {
    return this.http.get<Forecast>(`${this.baseUrl}/${farmId}/forecast`);
  }

  getHealth(farmId: number): Observable<FarmHealth> {
    return this.http.get<FarmHealth>(`${this.baseUrl}/${farmId}/health`);
  }

  private flightQuery(p: FlightParams): HttpParams {
    return new HttpParams()
      .set('altitude', String(p.altitude))
      .set('sideOverlap', String(p.sideOverlap))
      .set('frontOverlap', String(p.frontOverlap))
      .set('fov', String(p.fov))
      .set('speed', String(p.speed))
      .set('focus', p.focus);
  }

  getFlightPlan(farmId: number, p: FlightParams): Observable<FlightPlan> {
    return this.http.get<FlightPlan>(`${this.baseUrl}/${farmId}/flight-plan`, { params: this.flightQuery(p) });
  }

  downloadFlightPlan(farmId: number, p: FlightParams, format: 'kml' | 'geojson' | 'litchi'): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${farmId}/flight-plan/export`,
      { params: this.flightQuery(p).set('format', format), responseType: 'blob' });
  }

  getGeoreference(farmId: number): Observable<Georeference> {
    return this.http.get<Georeference>(`${this.baseUrl}/${farmId}/georeference`);
  }

  saveGeoreference(farmId: number, g: Georeference): Observable<Georeference> {
    return this.http.put<Georeference>(`${this.baseUrl}/${farmId}/georeference`, g);
  }

  applyGeoreference(farmId: number): Observable<Georeference> {
    return this.http.post<Georeference>(`${this.baseUrl}/${farmId}/georeference/apply`, {});
  }

  getDefectsGeoJson(farmId: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${farmId}/defects.geojson`, { responseType: 'blob' });
  }

  sendMonthlyReport(farmId: number): Observable<string> {
    return this.http.post(`${this.baseUrl}/${farmId}/send-monthly-report`, {}, { responseType: 'text' });
  }

  testWhatsapp(farmId: number): Observable<string> {
    return this.http.post(`${this.baseUrl}/${farmId}/test-whatsapp`, {}, { responseType: 'text' });
  }

  testWebhook(farmId: number): Observable<string> {
    return this.http.post(`${this.baseUrl}/${farmId}/test-webhook`, {}, { responseType: 'text' });
  }

  updatePricingSettings(farmId: number, request: FarmPricingSettingsRequest): Observable<Farm> {
    return this.http.put<Farm>(`${this.baseUrl}/${farmId}/pricing-settings`, request);
  }

  updateBrandingSettings(farmId: number, request: FarmBrandingSettingsRequest): Observable<Farm> {
    return this.http.put<Farm>(`${this.baseUrl}/${farmId}/branding-settings`, request);
  }

  uploadLogo(farmId: number, file: File): Observable<Farm> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<Farm>(`${this.baseUrl}/${farmId}/branding-logo`, formData);
  }

  removeLogo(farmId: number): Observable<Farm> {
    return this.http.delete<Farm>(`${this.baseUrl}/${farmId}/branding-logo`);
  }

  
  
  
  
  getLogoBlob(farmId: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${farmId}/branding-logo`, { responseType: 'blob' });
  }

  getWeather(farmId: number): Observable<WeatherOutlook> {
    return this.http.get<WeatherOutlook>(`${this.baseUrl}/${farmId}/weather`);
  }

  getContractors(farmId: number, radiusKm: number): Observable<Contractor[]> {
    return this.http.get<Contractor[]>(`${this.baseUrl}/${farmId}/contractors`, { params: { radiusKm } });
  }

  seedDemoFarm(): Observable<Farm> {
    return this.http.post<Farm>(API_BASE + '/api/demo/seed', {});
  }

  getUsers(farmId: number): Observable<UserSummary[]> {
    return this.http.get<UserSummary[]>(`${this.baseUrl}/${farmId}/users`);
  }

  assignUser(farmId: number, username: string): Observable<string> {
    return this.http.post(`${this.baseUrl}/${farmId}/users`, { username }, { responseType: 'text' });
  }

  unassignUser(farmId: number, username: string): Observable<string> {
    return this.http.delete(`${this.baseUrl}/${farmId}/users/${username}`, { responseType: 'text' });
  }
}
