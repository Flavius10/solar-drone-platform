import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PublicQuoteInfo, QuoteCompany, QuoteRequest } from '../models/quote.model';
import { API_BASE } from '../config/api.config';

@Injectable({
  providedIn: 'root'
})
export class QuoteService {
  private baseUrl = API_BASE + '/api/quotes';
  private publicUrl = API_BASE + '/api/public/quotes';

  constructor(private http: HttpClient) {}

  list(farmId: number | null): Observable<QuoteRequest[]> {
    let params = new HttpParams();
    if (farmId !== null) {
      params = params.set('farmId', String(farmId));
    }
    return this.http.get<QuoteRequest[]>(this.baseUrl, { params });
  }

  create(panelId: number, description: string, companies: QuoteCompany[]): Observable<QuoteRequest> {
    return this.http.post<QuoteRequest>(this.baseUrl, { panelId, description, companies });
  }

  addOffer(requestId: number, companyName: string, companyEmail: string, amount: number, notes: string): Observable<QuoteRequest> {
    return this.http.post<QuoteRequest>(`${this.baseUrl}/${requestId}/offers`, { companyName, companyEmail, amount, notes });
  }

  deleteOffer(offerId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/offers/${offerId}`);
  }

  getPublic(token: string): Observable<PublicQuoteInfo> {
    return this.http.get<PublicQuoteInfo>(`${this.publicUrl}/${token}`);
  }

  submitPublic(token: string, amount: number, notes: string): Observable<void> {
    return this.http.post<void>(`${this.publicUrl}/${token}`, { amount, notes });
  }
}
