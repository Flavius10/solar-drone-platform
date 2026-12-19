import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { RepairPriority } from '../models/priority.model';
import { API_BASE } from '../config/api.config';

@Injectable({
  providedIn: 'root'
})
export class PriorityService {
  private baseUrl = API_BASE + '/api/priorities';

  constructor(private http: HttpClient) {}

  getPriorities(farmId: number | null): Observable<RepairPriority[]> {
    let params = new HttpParams();
    if (farmId !== null) {
      params = params.set('farmId', String(farmId));
    }
    return this.http.get<RepairPriority[]>(this.baseUrl, { params });
  }
}
