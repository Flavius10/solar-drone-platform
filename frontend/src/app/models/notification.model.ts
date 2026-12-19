export interface AppNotification {
  id: number;
  panelId?: number;
  panelRow?: number;
  panelColumn?: number;
  inspectionId?: number;
  message: string;
  type: string;
  read: boolean;
  createdAt: string;
}
