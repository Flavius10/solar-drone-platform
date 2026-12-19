export interface DashboardStats {
  totalInspections: number;
  defectsFound: number;
  healthyPanels: number;
  totalEstimatedRepairCost: number;
  currency?: string;
}

export interface InspectionReport {
  id?: number;
  panelId?: number;
  panelRow?: number;
  panelColumn?: number;
  inspectionDate: string;
  fileName: string;
  status: string;
  defectType: string;
  confidenceScore: number;
  estimatedRepairCost: number;
  costCurrency?: string;
  inspectionType: string;
  processingStatus?: string;
  videoBatchId?: number;
  frameIndex?: number;
  frameTimestampSeconds?: number;
  uploadedBy?: string;
  feedbackStatus?: string | null;
  correctedDefectType?: string | null;
  detectionBoxes?: string | null;
  gpsMatchDistanceM?: number | null;
}

export interface ReviewTypeStat {
  defectType: string;
  correct: number;
  wrong: number;
  precisionPercent: number | null;
}

export interface ReviewStats {
  pending: number;
  reviewed: number;
  correct: number;
  wrong: number;
  precisionPercent: number | null;
  byType: ReviewTypeStat[];
}

export interface VideoInspectionBatch {
  id: number;
  farmId?: number;
  farmName?: string;
  inspectionType: string;
  status: 'PENDING' | 'EXTRACTING' | 'PROCESSING' | 'COMPLETE' | 'FAILED';
  totalFrames?: number;
  processedFrames?: number;
  errorMessage?: string;
  createdBy: string;
  createdAt: string;
}