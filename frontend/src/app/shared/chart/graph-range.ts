/** The dashboard's graph range (feature 028): each graph's own default period, or the last 30, 60 or 90 days. */
export type GraphRange = 'default' | 30 | 60 | 90;

/** Inclusive ISO local dates; days = the picked N. */
export interface DateSpan {
  start: string;
  end: string;
  days: 30 | 60 | 90;
}

/** In button order. */
export const GRAPH_RANGES: readonly { range: GraphRange; label: string }[] = [
  { range: 'default', label: 'Default' },
  { range: 30, label: '30d' },
  { range: 60, label: '60d' },
  { range: 90, label: '90d' },
];

/**
 * [today] and the N−1 days before it; null on Default or before the response (and its today) has arrived.
 * Date.UTC arithmetic on the ISO text, so no time zone or DST shifts it.
 */
export function rangeSpan(range: GraphRange, today: string | undefined): DateSpan | null {
  if (range === 'default' || today === undefined) {
    return null;
  }
  const [year, month, day] = today.split('-').map(Number);
  const start = new Date(Date.UTC(year, month - 1, day - (range - 1))).toISOString().slice(0, 10);
  return { start, end: today, days: range };
}

/** The items dated on or after the span's start; all of them on Default. */
export function inSpan<T>(items: T[], span: DateSpan | null, date: (item: T) => string): T[] {
  return span ? items.filter((item) => date(item) >= span.start) : items;
}

/** A time axis that runs exactly over the span; nothing on Default, so the options stay as before. */
export function timeAxisSpan(span: DateSpan | null): { min?: string; max?: string } {
  return span ? { min: span.start, max: span.end } : {};
}

/** "No data in the last 30 days". */
export function noDataText(span: DateSpan): string {
  return `No data in the last ${span.days} days`;
}

/** Swaps the ", last <period>" ending of a default chart label for the span: "…, last 30 days". */
export function chartLabel(defaultLabel: string, span: DateSpan | null): string {
  const cut = defaultLabel.lastIndexOf(', last ');
  return span && cut >= 0 ? `${defaultLabel.slice(0, cut)}, last ${span.days} days` : defaultLabel;
}
