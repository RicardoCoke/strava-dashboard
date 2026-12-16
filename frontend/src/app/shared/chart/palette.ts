/**
 * The dark theme colours for ECharts (which draws on a canvas and can't read CSS variables).
 * Same values as the --color-* tokens in src/styles.scss.
 */
export const palette = {
  background: '#0b0d0f',
  surface: '#17191c',
  surfaceRaised: '#22262a',
  border: '#2a2e33',
  text: '#f2f4f5',
  textMuted: '#9aa3ad',
  accent: '#00f19f',
  secondary: '#6f8299',
  worse: '#ff6b4a',
  treadmill: '#a78bfa',
  // Long runs in the efficiency factor chart (feature 014).
  longRun: '#f5b942',
  // The "watch" drift zone (feature 013).
  caution: '#ffc857',
  grid: 'rgba(255, 255, 255, 0.06)',
  // Training load lines (feature 005), reusing the values above.
  fitness: '#00f19f',
  fatigue: '#a78bfa',
  form: '#f2f4f5',
  // The race-day form ready band (feature 011): the accent at 12 %.
  readyBand: 'rgba(0, 241, 159, 0.12)',
  // Resting HR and HRV lines (feature 015), reusing the values above.
  restingHr: '#a78bfa',
  hrv: '#00f19f',
  // The ring colours (feature 020), for the Recovery page graphs (feature 023).
  sleep: '#7ba1bb',
  strain: '#0093e7',
  recoveryGreen: '#16ec06',
  recoveryYellow: '#ffde00',
  recoveryRed: '#ff0026',
  // The window of the compare chart's 2x/4x scroll bar (feature 025): the accent at 12 %.
  zoomWindow: 'rgba(0, 241, 159, 0.12)',
  // The sick-day band (feature 026): a muted dark red behind the day.
  sickBand: 'rgba(140, 20, 35, 0.4)',
  // The weight chart (feature 032), reusing textMuted, accent and readyBand.
  weighIn: '#9aa3ad',
  weightTrend: '#00f19f',
  weightBand: 'rgba(0, 241, 159, 0.12)',
  // Heart-rate zones Z1 to Z7 (feature 035).
  hrZones: ['#3db49d', '#3db43d', '#fcd548', '#fc9c48', '#e34072', '#8a63d6', '#797386'],
} as const;
