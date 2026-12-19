export interface QuoteOffer {
  id: number;
  companyName: string;
  companyEmail?: string | null;
  amount?: number | null;
  notes?: string | null;
  status: 'INVITED' | 'RECEIVED';
  source: 'EMAIL' | 'MANUAL';
  emailSent?: boolean | null;
  invitedAt?: string;
  receivedAt?: string | null;
}

export interface QuoteRequest {
  id: number;
  farmId: number;
  panelId: number;
  rowNumber: number;
  columnNumber: number;
  panelLabel?: string | null;
  defectType: string;
  confidence?: number | null;
  estimatedCost?: number | null;
  currency: string;
  description?: string | null;
  createdBy?: string | null;
  createdAt: string;
  offers: QuoteOffer[];
  receivedCount: number;
  medianAmount?: number | null;
  averageAmount?: number | null;
}

export interface QuoteCompany {
  name: string;
  email: string;
}

export interface PublicQuoteInfo {
  companyName: string;
  farmName: string;
  location?: string | null;
  panel: string;
  wattage?: number | null;
  defectType: string;
  confidence?: number | null;
  description?: string | null;
  currency: string;
  status: string;
  amount?: number | null;
  notes?: string | null;
}
