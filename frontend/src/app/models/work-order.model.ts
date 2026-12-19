export type WorkOrderStatus = 'OPEN' | 'ASSIGNED' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';

export interface WorkOrder {
  id: number;
  panelId: number;
  farmId?: number;
  farmName?: string;
  panelRow: number;
  panelColumn: number;
  panelLatitude?: number | null;
  panelLongitude?: number | null;
  inspectionId?: number;
  title: string;
  description?: string;
  status: WorkOrderStatus;
  createdBy: string;
  assignedTo?: string;
  createdAt: string;
  updatedAt: string;
  resolvedAt?: string | null;
  monthlyLossBefore?: number | null;
  lossCurrency?: string | null;
  photoCount?: number;
  reinspectionStatus?: 'PENDING' | 'FIXED' | 'STILL_DEFECT' | null;
  recoveredMonthly?: number | null;
}

export interface CreateWorkOrderRequest {
  panelId: number;
  inspectionId?: number;
  title: string;
  description?: string;
}

export interface AssignWorkOrderRequest {
  assignedTo: string;
}

export interface UpdateWorkOrderStatusRequest {
  status: WorkOrderStatus;
}
