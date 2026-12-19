export interface Farm {
  id: number;
  name: string;
  location?: string;
  defaultWattage?: number;
  defaultTier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
  criticalConfidenceThreshold?: number;
  criticalDefectTypes?: string[];
  webhookUrl?: string;
  whatsappPhone?: string;
  whatsappApiKey?: string;
  whatsappConfigured?: boolean;
  monthlyReportEnabled?: boolean;
  reportRecipients?: string;
  currency?: 'USD' | 'EUR' | 'RON';
  laborRatePerHour?: number;
  energyPricePerKwh?: number;
  peakSunHours?: number;
  reportCompanyName?: string;
  reportAccentColor?: string;
  hasReportLogo?: boolean;
}

export interface CreateFarmRequest {
  name: string;
  location?: string;
}

export interface FarmDefaultsRequest {
  defaultWattage?: number;
  defaultTier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
}

export interface FarmNotificationSettingsRequest {
  criticalConfidenceThreshold?: number;
  criticalDefectTypes?: string[];
  webhookUrl?: string;
  whatsappPhone?: string;
  whatsappApiKey?: string;
  whatsappConfigured?: boolean;
  monthlyReportEnabled?: boolean;
  reportRecipients?: string;
}

export interface FarmPricingSettingsRequest {
  currency?: 'USD' | 'EUR' | 'RON';
  laborRatePerHour?: number;
  energyPricePerKwh?: number;
  peakSunHours?: number;
}

export interface FarmBrandingSettingsRequest {
  reportCompanyName?: string;
  reportAccentColor?: string;
}

export const DEFECT_TYPES: string[] = [
  'CRACK', 'DIODE_FAILURE', 'HOTSPOT', 'PID_EFFECT', 'OBSTRUCTION',
  'SOILING_LIGHT', 'SOILING_MODERATE', 'SOILING_HEAVY', 'BIRD_DROPPINGS'
];

export interface Georeference {
  originLat: number | null;
  originLon: number | null;
  bearingDeg: number | null;
  rowSpacingM: number | null;
  colSpacingM: number | null;
  panelsWithCoordinates: number | null;
  panelsTotal: number | null;
}
