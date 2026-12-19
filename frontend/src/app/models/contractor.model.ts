export interface Contractor {
  name: string;
  category: 'SOLAR' | 'ELECTRICIAN' | 'ENERGY';
  phone?: string | null;
  email?: string | null;
  website?: string | null;
  address?: string | null;
  distanceKm: number;
  latitude: number;
  longitude: number;
  solarSpecialist: boolean;
  score: number;
  mapUrl: string;
}
