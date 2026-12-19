export interface Panel {
  id?: number;
  farmId?: number;
  farmName?: string;
  rowNumber: number;
  columnNumber: number;
  label?: string;
  wattage?: number;
  tier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
  effectiveWattage?: number;
  effectiveTier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
  installDate?: string | null;
  warrantyYears?: number | null;
  warrantyEndDate?: string | null;
  underWarranty?: boolean | null;
}

export interface PanelGridStatus {
  panelId: number;
  rowNumber: number;
  columnNumber: number;
  label?: string;
  latestStatus: string;
  latestDefectType?: string;
  latestConfidenceScore?: number;
  latestEstimatedRepairCost?: number;
  latestCostCurrency?: string;
  lastInspectionDate?: string;
  wattage?: number;
  tier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
  effectiveWattage?: number;
  effectiveTier?: 'BUDGET' | 'STANDARD' | 'PREMIUM';
}

export interface BulkImportResult {
  created: number;
  skipped: number;
  errors: string[];
}