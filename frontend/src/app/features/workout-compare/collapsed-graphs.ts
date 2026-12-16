import { METRICS, MetricKey } from './workout-compare.options';

// The graphs collapsed in this browser, for either person: a view setting, no personal data.
const KEY = 'sd.compare.collapsedGraphs';

/** Nothing is collapsed when nothing usable is stored or storage is unavailable. */
export function readCollapsedGraphs(): MetricKey[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(KEY) ?? '[]');
    return Array.isArray(stored)
      ? METRICS.map((metric) => metric.key).filter((key) => stored.includes(key))
      : [];
  } catch {
    return [];
  }
}

export function writeCollapsedGraphs(collapsed: MetricKey[]): void {
  try {
    localStorage.setItem(KEY, JSON.stringify(collapsed));
  } catch {
    // Storage disabled: the graphs are just open again next time.
  }
}
