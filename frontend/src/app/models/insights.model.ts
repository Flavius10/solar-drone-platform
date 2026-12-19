export interface RowAlert {
  rowNumber: number;
  defectiveCount: number;
  totalPanels: number;
  sharePercent: number;
  dominantDefect: string;
  probableCause: string;
  monthlyLoss: number;
  currency: string;
  contiguous: boolean;
  panelIds: number[];
}

export interface PlanTask {
  type: 'REPAIR' | 'CLEANING' | 'INSPECT';
  panelId?: number | null;
  rowNumber?: number | null;
  columnNumber?: number | null;
  defectType?: string | null;
  monthlyLoss: number;
  currency?: string | null;
}

export interface PlanDay {
  date: string;
  condition?: string | null;
  rainMm?: number | null;
  temperatureMax?: number | null;
  repairOk: boolean;
  cleaningOk: boolean;
  tasks: PlanTask[];
}

export interface MaintenancePlan {
  weatherAvailable: boolean;
  bestCleaningDate?: string | null;
  days: PlanDay[];
  unscheduledRepairs: number;
  locationName?: string | null;
}

export interface HealthPart {
  key: 'defects' | 'loss' | 'coverage' | 'followUp';
  score: number;
  weight: number;
}

export interface HealthRecommendation {
  key: 'CREATE_WORK_ORDERS' | 'INSPECT_STALE' | 'FIX_TOP_LOSSES' | 'ALL_GOOD';
  count: number;
}

export interface FarmHealth {
  score: number;
  grade: 'A' | 'B' | 'C' | 'D' | 'E';
  parts: HealthPart[];
  totalPanels: number;
  defectivePanels: number;
  neverInspected: number;
  stalePanels: number;
  coveragePercent: number;
  monthlyLoss: number;
  currency: string;
  staleDays: number;
  recommendations: HealthRecommendation[];
}

export type FlightFocus = 'ALL' | 'DEFECTS' | 'STALE' | 'ATTENTION';

export interface FlightParams {
  altitude: number;
  sideOverlap: number;   // 0..1
  frontOverlap: number;  // 0..1
  fov: number;
  speed: number;
  focus: FlightFocus;
}

export interface FlightPoint {
  lat: number;
  lon: number;
  altitude: number;
  heading: number;
  lane: number;
}

export interface FlightPanelDot {
  lat: number;
  lon: number;
  row: number;
  column: number;
  state: 'DEFECT' | 'STALE' | 'OK';
}

export interface FlightPlan {
  waypoints: FlightPoint[];
  panels: FlightPanelDot[];
  lanes: number;
  distanceM: number;
  durationMin: number;
  photos: number;
  footprintM: number;
  photoIntervalM: number;
  batteriesNeeded: number;
  focus: FlightFocus;
  focusRows: number[] | null;
  altitude: number;
  speed: number;
}

export type TrendLabel = 'WORSENING' | 'STABLE' | 'IMPROVING' | 'INSUFFICIENT_DATA';

export interface ForecastMonth {
  month: string;       // YYYY-MM
  defectRate: number;  // 0..1
  inspected?: number;
  defects?: number;
}

export interface AtRiskPanel {
  panelId: number;
  rowNumber: number;
  columnNumber: number;
  label: string | null;
  lastDefect: string | null;
  currentSeverity: number;
  projectedSeverity: number;
  addedMonthlyLoss: number;
  slopePer30Days: number;
  inspections: number;
}

export interface Forecast {
  history: ForecastMonth[];
  projection: ForecastMonth[];
  farmTrend: TrendLabel;
  currentMonthlyLoss: number;
  projectedMonthlyLoss: number;
  currency: string;
  horizonDays: number;
  panelsAnalyzed: number;
  worsening: number;
  stable: number;
  improving: number;
  insufficientData: number;
  atRisk: AtRiskPanel[];
}
