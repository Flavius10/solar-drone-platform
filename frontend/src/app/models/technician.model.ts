export interface Technician {
  id?: number;
  name: string;
  company?: string | null;
  email?: string | null;
  phone?: string | null;
  area?: string | null;
  specialties?: string | null;
  rating?: number | null;
  notes?: string | null;
  active?: boolean;
}
