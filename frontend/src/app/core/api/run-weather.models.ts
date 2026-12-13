export type WeatherCondition = 'sun' | 'cloud' | 'rain';

/** The forecast for the 09:00-11:00 running window of one day (feature 018). */
export interface RunWeatherDay {
  /** ISO local date. */
  date: string;
  condition: WeatherCondition;
  /** Total mm in the window for `rain`, otherwise null. */
  rainMm: number | null;
  /** The whole day's min / max temperature (°C) and highest wind (km/h), feature 031; null when unknown. */
  tempMinC: number | null;
  tempMaxC: number | null;
  windKmh: number | null;
  /** 0..359, the direction the wind comes from; `windFrom` is its compass point ("NW"), null exactly when this is. */
  windFromDeg: number | null;
  windFrom: string | null;
}

export interface RunWeatherResponse {
  days: RunWeatherDay[];
}
