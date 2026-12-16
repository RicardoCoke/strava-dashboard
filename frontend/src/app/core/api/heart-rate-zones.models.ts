// The seven heart-rate zones (feature 035), shared by the dashboard and compare responses.
// Mirrors backend api/HeartRateZonesDtos.kt.

export interface HeartRateZone {
  name: string;
  /** Share of LTHR, e.g. "84–89%". */
  percentRange: string;
  /** e.g. "147–155". */
  bpmRange: string;
}

export interface HeartRateZones {
  lthrBpm: number;
  /** One line naming every zone and its range. */
  label: string;
  /** Always 7, Z1 first. */
  zones: HeartRateZone[];
}
