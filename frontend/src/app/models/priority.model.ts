export interface RepairPriority {
  inspectionId: number;
  panelId: number;
  farmId: number;
  rowNumber: number;
  columnNumber: number;
  panelLabel?: string;
  defectType: string;
  confidence?: number;
  wattage: number;
  currency: string;
  repairCost: number;
  monthlyLossKwh: number;
  monthlyLossMoney: number;
  paybackDays?: number | null;
  priorityScore: number;
  rank: number;
  costSource?: 'ESTIMATE' | 'QUOTES';
  quoteCount?: number;
  underWarranty?: boolean | null;
  warrantyEndDate?: string | null;
}
