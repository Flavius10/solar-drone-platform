export interface WeatherDay {
  date: string;
  precipitationMm: number | null;
  temperatureMax: number | null;
  weatherCode: number | null;
  condition: string;
}

export interface WeatherOutlook {
  locationName: string;
  days: WeatherDay[];
  cleaningAdvice: 'POSTPONE_RAIN' | 'GOOD_WINDOW';
  rainDate: string | null;
  inspectAfterDate: string | null;
}
