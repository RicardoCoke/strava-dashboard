import type { EChartsCoreOption } from 'echarts/core';

/** Feature 024: pinch zooms the horizontal axis; one finger keeps scrolling the page. */
export const TOUCH_ZOOM = {
  type: 'inside' as const,
  xAxisIndex: 0,
  filterMode: 'none' as const,
  start: 0,
  end: 100,
  minSpan: 5,
  zoomOnMouseWheel: false,
  moveOnMouseWheel: false,
  moveOnMouseMove: false,
  // Otherwise ECharts blocks one-finger page scroll over the plot area.
  preventDefaultMouseMove: false,
};

/** A chart with its own dataZoom (the compare graphs, feature 035) keeps it instead. */
export function withTouchZoom(options: EChartsCoreOption, touch: boolean): EChartsCoreOption {
  return touch && !options['dataZoom'] ? { ...options, dataZoom: [TOUCH_ZOOM] } : options;
}
