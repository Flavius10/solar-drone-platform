export interface AuditLogEntry {
  id: number;
  username: string;
  action: string;
  details: string;
  timestamp: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}