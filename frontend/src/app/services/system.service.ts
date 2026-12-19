import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_BASE } from '../config/api.config';

export interface SystemCheck {
  name: string;
  ok: boolean;
  detail?: string | null;
}

export interface SystemStatus {
  checks: SystemCheck[];
  counts: { [key: string]: number };
}

@Injectable({
  providedIn: 'root'
})
export class SystemService {
  private baseUrl = API_BASE + '/api/system';

  constructor(private http: HttpClient) {}

  getStatus(): Observable<SystemStatus> {
    return this.http.get<SystemStatus>(`${this.baseUrl}/status`);
  }
}
