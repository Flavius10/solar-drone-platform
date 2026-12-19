import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Technician } from '../models/technician.model';
import { API_BASE } from '../config/api.config';

@Injectable({
  providedIn: 'root'
})
export class TechnicianService {
  private baseUrl = API_BASE + '/api/technicians';

  constructor(private http: HttpClient) {}

  list(): Observable<Technician[]> {
    return this.http.get<Technician[]>(this.baseUrl);
  }

  create(t: Technician): Observable<Technician> {
    return this.http.post<Technician>(this.baseUrl, t);
  }

  update(id: number, t: Technician): Observable<Technician> {
    return this.http.put<Technician>(`${this.baseUrl}/${id}`, t);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }
}
