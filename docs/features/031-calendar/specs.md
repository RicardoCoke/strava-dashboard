# Spec: Calendar tab

**Feature ID:** 031 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-13

## Summary
A new "Calendar" page (`/calendar`, a fifth entry in the side menu) shows one row per Monday-to-Sunday week, newest on top: next week, then the current week and the 11 weeks before it, with a "Load older weeks" button that adds 12 more. Each day holds one card per run (time, km, avg HR, pace, GAP for old Strava runs, load, a 3-zone time bar and the name). A summary column gives the week's time, km, load, elevation, Fitness / Fatigue / Form, ramp and a zone-mix word. All run numbers come from one new endpoint, `GET /api/calendar?weeks=N`, built from the local store with 005's load rules. The existing `GET /api/run-weather` (018) gains min/max temperature and wind, which the page shows on today and every later day it displays, so next week has weather on each day.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | A "Calendar" entry in the side menu opens `/calendar`, a lazy-loaded page with the shared header | Must |
| R2 | `GET /api/calendar?weeks=N` returns next week plus the current and N−1 past Monday–Sunday weeks, newest first, with runs on their local start date, from the local store only, per person | Must |
| R3 | The page shows the last 12 weeks with next week on top, and a "Load older weeks" button adds 12 more until the stored history ends | Must |
| R4 | Each day shows its date, today is clearly highlighted, and a day without a run is a visibly empty tile | Must |
| R5 | The backend gives each run its moving time, km, pace, avg HR, 005 training load, seconds per 005 HR zone and, when Strava splits allow, GAP | Must |
| R6 | Each run is a read-only card on its day showing those values and the run name. Two runs on a day give two cards | Must |
| R7 | The backend gives each past or current week its total time, km, 005 load, elevation gain, Fitness / Fatigue / Form at the week's end (today for the current week) and 005 ramp | Must |
| R8 | Each week gets a zone-mix word (Base, Polarized, Pyramid or Threshold) from a fixed rule on its easy / subT / hard time | Must |
| R9 | A summary column on each week row shows the week label and the R7 and R8 values | Must |
| R10 | The Open-Meteo call and `GET /api/run-weather` add daily min/max temperature and wind speed and direction, with 018's rules otherwise unchanged | Must |
| R11 | The calendar shows the forecast (icon, rain, temperature, wind with a direction arrow) on each displayed day the forecast covers, with the Open-Meteo credit, and never shows planned sessions | Must |
| R12 | Below 720 px the days stack one per row under the week summary. From 720 px a week is a summary column plus 7 day columns | Must |
| R13 | The Ricardo / Marina switch reloads the calendar for that person and never shows the previous person's runs | Must |
| R14 | The page has loading, error, empty and normal states, a load-more failure state, and a quiet reload after a background sync | Must |
| R15 | Each week can be collapsed to its summary line and expanded again (added after release, 2026-12-13) | Must |

## Acceptance criteria

**Conventions.** `today = LocalDate.now(clock.withZone(zone))` (server zone, as in every other feature). A run's day is `run.localDate` (`startLocal`, which is Garmin's `startTimeLocal` or Strava's `start_date_local`). Unless stated otherwise, examples use today = **2026-12-09 (Wednesday)**, so the current week is 2026-12-07..13 and next week is 2026-12-14..20, and **LTHR 175**, so `HrZones.of(175)` gives easy < 153, subT 153–175 and hard > 175. All test data is invented.

### R1 — Calendar tab
- **AC1.1** Given the menu is open on any page, then it lists exactly five links in this order: Performance (`/`), Recovery (`/recovery`), Calendar (`/calendar`), Compare (`/compare`), Plan builder (`/plan-builder`). Given the URL is `/calendar`, then only "Calendar" has `aria-current="page"` and the `active` class.
- **AC1.2** Given the browser opens or refreshes `/calendar`, then the Calendar page renders. The route uses `loadComponent` → `CalendarShell`. In production the existing Ktor SPA fallback serves it, so there's no backend change for the page route.
- **AC1.3** Given the page renders, then its header matches Recovery's: `<header class="page-header">` holding `.header-start` (`<app-nav-menu />`, `<h1>Calendar</h1>`) and `.header-actions` (`<app-person-switch />`, `<app-weekly-summary-bell />`).

### R2 — `GET /api/calendar`
- **AC2.1** Given `weeks=12`, then the response is 200 with 13 weeks. The first is `weekStart 2026-12-14`, `kind "next"`. The second is `2026-12-07`, `kind "current"`. Then come 11 weeks of `kind "past"` down to `2026-09-21`. Each `weekEnd = weekStart + 6 days`, starts go down by exactly 7 days, and there are no gaps.
- **AC2.2** Each week has exactly 7 `days`, Monday to Sunday, ascending. Exactly one day in the whole response has `isToday: true` (`2026-12-09`).
- **AC2.3** Runs sit on `run.localDate`. A run with `startLocal 2026-12-07T00:30` and `startUtc 2026-12-06T23:30Z` is on 2026-12-07 in the current week. A run with `startLocal 2026-12-06T23:50` is on Sunday 2026-12-06 in the previous week. Two runs on one day are ordered by `startLocal`, earliest first.
- **AC2.4** Given the week 2026-10-19..25, which holds the DST change on 2026-10-25, then it has exactly 7 date entries. Bucketing uses dates only, never hours.
- **AC2.5** The oldest week served is the Monday of the week holding `TrainingLoadCalculator.windowStart(today)` (today − 6 months). Runs before that are pruned by 005's retention. For 2026-12-09 that's 2026-06-08, so 27 weeks are available. Given `weeks=12`, then `hasOlder` is `true`. Given `weeks=27`, then 28 weeks are returned (next plus 27), the last starts on 2026-06-08, and `hasOlder` is `false`. Given `weeks=52`, the response is the same as for `weeks=27`.
- **AC2.6** Given `weeks` is missing, not a whole number, or outside 1..52 (for example `0`, `53`, `abc` or `1.5`), then the response is 400 `{"error":"invalid_weeks","message":"weeks must be a whole number from 1 to 52."}`.
- **AC2.7** Next week always has `totals: null`. Its days hold runs only if a run's local date falls there (see Edge cases).
- **AC2.8** Given `X-Person: marina`, then only Marina's database is read. Given Ricardo (or no header), only his. Given Marina isn't configured, then the existing 404 `person_not_configured` applies. `/api/calendar?weeks=12` is added to the route list in `PersonIsolationTest`.
- **AC2.9** The endpoint reads `runs.findAll()` only. It makes no Garmin or Open-Meteo request (the test engines receive zero requests) and writes nothing.
- **AC2.10** Given no stored runs, then the response is 200 with all weeks present, every `runs` array empty, and totals as in AC7.7.

### R3 — Weeks shown and "Load older weeks"
- **AC3.1** Given the page opens, then it sends `GET /api/calendar?weeks=12` and renders one `.week` per response week, in response order (next week at the top).
- **AC3.2** Given `hasOlder: true`, then a `<button type="button" class="retry load-older">Load older weeks</button>` follows the last week, centred, in the app's shared accent-outline pill style (`.retry`). Given `false`, there's no such button.
- **AC3.3** Given the button is clicked, then `GET /api/calendar?weeks=24` is sent. The current rows stay visible, and the button is disabled with the text "Loading…". On success the rows are replaced by the response (25 weeks). The next click sends `weeks=36`.
- **AC3.4** Given a reload, then the page starts again at `weeks=12`. Nothing is written to `localStorage` or `sessionStorage`.

### R4 — Day headers, today, empty days
- **AC4.1** Each day tile has a `.day-date` holding `formatShortDate(date)`, for example `Tue 8 Dec`.
- **AC4.2** The day with `isToday` has the class `today`, `aria-current="date"` and a `.badge` reading "Today". It uses 004's today look: accent border with a 1 px inset shadow and a 12 % accent tint. No other day has any of these.
- **AC4.3** Given a day without runs (past, today or future), then its tile still renders with the same border, its date and any weather (R11). It has no `.run-card` and no placeholder text. From 720 px it fills its grid cell to the row height, so an empty week shows 7 bordered tiles.

### R5 — Run values (backend)
- **AC5.1** `distanceKm = distance.toKmOneDecimal()`, so 10 049 m → `10.0` and 10 050 m → `10.1`.
- **AC5.2** `movingTimeSeconds = movingTime` when it's above 0, otherwise `null`. `paceSecondsPerKm = CompareCalculator.averagePace(run)`, so 3010 s over 10 000 m → `301`. It's `null` when the moving time or distance is missing or 0.
- **AC5.3** `averageHeartRateBpm = roundHalfUpToInt(averageHeartRateBpm)` when it's above 0, so 141.5 → `142`. Otherwise it's `null`.
- **AC5.4** `load = roundOneDecimal(TrimpCalculator.load(histogram, zones))` when the LTHR is valid and the run counts under 005's rule (`TrainingLoadCalculator.countedHistogram`: average HR present and histogram `COMPUTED`). Otherwise it's `null`. Example: histogram `{140: 1800, 160: 1100, 180: 110}` → 30 + 36.67 + 5.5 = `72.2`.
- **AC5.5** `zoneSeconds = {easy, subt, hard}`: the histogram seconds summed per `zones.zoneOf(bpm)`, under the same condition as AC5.4, otherwise `null`. For the example above that's `{1800, 1100, 110}`. The three always add up to the histogram's total.
- **AC5.6** `gapSecondsPerKm = paceOf(Σ tᵢ, Σ gasᵢ × tᵢ)` over the splits with `gradeAdjustedSpeed > 0` and `movingTime > 0`, where tᵢ is the split's moving time and gasᵢ its grade-adjusted speed in m/s. Example: (300 s, 3.5 m/s) and (320 s, 3.2 m/s) → 620 s over 2074 m → `299`. It's `null` when no split qualifies: every Garmin run (FIT files have no GAS), and Strava runs without stored splits.
- **AC5.7** `id` is the stored activity id, and `name` is the stored name as-is (it can be `""`).

### R6 — Run card
- **AC6.1** Each run in a day becomes one `.run-card` in that tile, in response order. Two runs give two cards.
- **AC6.2** Card lines, top to bottom, follow S3's order:
  1. `.run-time` `formatRaceTime(movingTimeSeconds)` (e.g. `50:10`, `1:32:10`) and `.run-km` `10.0 km`
  2. `.run-hr` `142 bpm`
  3. `.run-pace` `5:01 /km`, followed by `.run-gap` `GAP 4:59 /km` only when `gapSecondsPerKm` isn't null
  4. `.run-load` `Load 72.2`
  5. `.zone-bar` (AC6.4)
  6. `.run-name`
- **AC6.3** Null values: time `—`, pace `— /km`, HR `— bpm`, load `Load —`. Given `gapSecondsPerKm` null, there's no `.run-gap` element.
- **AC6.4** The `.zone-bar` is present only when `zoneSeconds` isn't null and its sum is above 0. It has `role="img"` and three `.zone` children with `data-zone="easy|subt|hard"`, `style.flex-grow` equal to the seconds, and colours `--color-accent`, `--color-caution` and `--color-worse`. Its `aria-label` is `Time in zones: easy 30 min, subT 18 min, hard 2 min`, with each value rounded to whole minutes, half up.
- **AC6.5** `.run-name` shows the name by text interpolation. A blank name shows `Run`. A name like `<b>x</b>` shows literally. There's no `[innerHTML]`.
- **AC6.6** Cards are read-only: no `<a>`, no `<button>`, no `tabindex` and no click handler.

### R7 — Week totals (backend)
`loads = TrainingLoadCalculator.dailyLoads(runs, zones, today)`, and `ramp(week) = RampRate.weekRamp(loads, weekStart, today, weekToDate = weekStart == current Monday)`.
- **AC7.1** `movingTimeSeconds` = the sum of the week's run moving times, with null counted as 0. `distanceKm = Meters(Σ distance).toKmOneDecimal()`.
- **AC7.2** `load = roundOneDecimal(ramp(week).load)`: 005's week load, the daily loads from Monday to min(Sunday, today). Test: the current week equals `/api/training-load` `ramp.thisWeek.load`, and the previous week equals `ramp.lastWeek.load`, for the same store.
- **AC7.3** `elevationGainMeters = roundHalfUpToInt(Σ CompareCalculator.elevationGain(run))` over runs with a known gain (025's rule: the sum of positive per-km split elevation differences). It's `null` when no run in the week has one. Example: splits +12, −5 and +8 m → `20`.
- **AC7.4** For D = min(weekEnd, today): `fitness = roundOneDecimal(rollingAverage(loads, D, 42))` and `fatigue = roundOneDecimal(rollingAverage(loads, D, 7))`. `form` is rounded from the unrounded difference. Test: the current week equals `/api/training-load` `latest`, and a past week equals that endpoint's `days` entry for its Sunday.
- **AC7.5** `rampPercent = ramp(week).changePercent` and `rampWarning = ramp(week).warning` (005: above 10 % and the previous week not light). Test: the current week equals 005 `ramp.thisWeek`, and the previous week equals `ramp.lastWeek`. Given the previous week had no load, then `rampPercent` is `null` and `rampWarning` is `false`.
- **AC7.6** `zoneMix` = the R8 word for the summed `zoneSeconds` of the week's counted runs.
- **AC7.7** Given a past week without runs, then `movingTimeSeconds 0`, `distanceKm 0.0`, `load 0.0`, `elevationGainMeters null` and `zoneMix null`. Fitness, fatigue, form and ramp are still computed.
- **AC7.8** Given the LTHR is unset or invalid, then `load`, `fitness`, `fatigue`, `form`, `rampPercent` and `zoneMix` are `null` and `rampWarning` is `false`. Each run's `load` and `zoneSeconds` are `null`. The response is still 200, and time, km, elevation, pace, HR and GAP are unaffected.

### R8 — Zone-mix rule
E, M and H are the week's easy, subT and hard seconds, and T = E + M + H. The rules are checked in order with integer maths:
1. T = 0 → `null`
2. 10·E ≥ 9·T (easy at least 90 %) → `"Base"`
3. H > M → `"Polarized"`
4. 4·M ≥ T (subT at least 25 %) → `"Threshold"`
5. otherwise (E > M ≥ H) → `"Pyramid"`

- **AC8.1** Given the following (E, M, H) seconds, then the result is as shown:

| E | M | H | Result |
|---|---|---|---|
| 0 | 0 | 0 | null |
| 5400 | 300 | 0 | Base |
| 5400 | 600 | 0 | Base (exactly 90 %) |
| 7000 | 500 | 1000 | Polarized |
| 8000 | 1500 | 500 | Pyramid |
| 6000 | 3000 | 1000 | Threshold |
| 6000 | 2000 | 0 | Threshold (exactly 25 %) |
| 3000 | 1000 | 1000 | Pyramid (H = M is not Polarized, M = 20 %) |
| 1000 | 0 | 4000 | Polarized |

### R9 — Week summary column
- **AC9.1** Each `.week` starts, in DOM order, with a `.week-summary` that holds `.week-label` `formatDayMonth(weekStart) + ' – ' + formatDayMonth(weekEnd)` (e.g. `7 Dec – 13 Dec`). The current week adds a `.tag` reading "This week", and next week a `.tag` reading "Next week". Past weeks have no tag. The week is a `<section>` with `aria-label="Week 7 Dec – 13 Dec"`.
- **AC9.2** Given `totals` isn't null, then the summary holds a `<dl>` with exactly these rows, in order (`dt` → `dd`):

| Label | Value | Example |
|---|---|---|
| Time | `formatRaceTime` | `1:32:10` |
| Distance | 1 decimal + ` km` | `18.0 km` |
| Load | `formatOneDecimal` | `114.2` |
| Elevation | whole number + ` m` | `64 m` |
| Fitness | `formatOneDecimal` | `41.3` |
| Fatigue | `formatOneDecimal` | `52.6` |
| Form | `formatSignedOneDecimal` | `-11.3` |
| Ramp | signed whole % | `+12%`, `-5%`, `0%` |
| Zone mix | the word | `Pyramid` |

  Any null value shows `—`.
- **AC9.3** Given `rampWarning: true`, then the Ramp `dd` has the class `warning` (text colour `--color-worse`). Otherwise it doesn't.
- **AC9.4** Given next week (`totals: null`), then its summary has only the label and tag, with no `<dl>`.

### R10 — Forecast extension (backend)
- **AC10.1** Given a location, then the Open-Meteo request (one per location, as before) has exactly these parameters: `latitude`, `longitude`, `hourly=precipitation,cloud_cover`, `daily=temperature_2m_min,temperature_2m_max,wind_speed_10m_max,wind_direction_10m_dominant`, `forecast_days=16` and `timezone=auto`. Open-Meteo's default units apply: °C and km/h.
- **AC10.2** Each `daily.time[i]` (a local date) is paired with index i of the four daily arrays. Null values stay null. Given daily arrays of different lengths than `daily.time`, then the result is `Unavailable` after one attempt, logging only the reason as 018 does. Given the body has no `daily` object, then every new field is null and the hourly result is unchanged.
- **AC10.3** Each `/api/run-weather` day gets five fields:
  - `tempMinC` and `tempMaxC`: `roundHalfUpToInt` of the daily min and max
  - `windKmh`: `roundHalfUpToInt` of `wind_speed_10m_max`
  - `windFromDeg`: `floorMod(roundHalfUpToInt(dominant direction), 360)`
  - `windFrom`: the 8-point compass label, `["N","NE","E","SE","S","SW","W","NW"][floorMod(roundHalfUpToInt(windFromDeg / 45.0), 8)]`

  Each is null when its source value is null, and `windFrom` is null exactly when `windFromDeg` is. Example: 3.6 / 10.5 °C, 17.5 km/h and 312° give `4`, `11`, `18`, `312` and `"NW"`.
- **AC10.4** Compass boundaries: 0 → N, 22 → N, 23 → NE, 337 → NW, 338 → N, 359.6 → `windFromDeg 0` → N.
- **AC10.5** 018 doesn't change otherwise:
  - the condition and `rainMm` rules stay the same
  - days run from today
  - a day missing any 09:00–11:00 condition value is still left out, even if its daily values exist
  - 404 `weather_not_configured` and 503 `weather_unavailable` stay the same
  - there's no cache, and nothing is stored

  On the marathon date, the new fields come from Valencia's fetch, like the condition.
- **AC10.6** The Build calendar (004) renders exactly as before. It ignores the new fields, and its existing tests pass with only their fixtures extended by the new null fields.

### R11 — Weather on the calendar
- **AC11.1** Given the page opens, then it also sends one `GET /api/run-weather`, independent of the calendar request. Days are joined by `date`.
- **AC11.2** Given a displayed day with a forecast, then its tile has one `.weather` with `data-condition`, and an `<app-weather-icon>` whose accessible name is `Forecast 09:00-11:00: sunny|cloudy|rain` (004's labels). The tile also has:
  - `.rain-mm` `1.2 mm` on rain days
  - `.temp` `4–11°C` when both temperatures are non-null
  - `.wind` when `windKmh` is non-null: the text `18 km/h` and `aria-label="Wind up to 18 km/h from NW"` (without ` from …` when `windFromDeg` is null), plus an arrow `<svg aria-hidden="true">` rotated `(windFromDeg + 180) mod 360` degrees so it points downwind. There's no arrow when `windFromDeg` is null.
- **AC11.3** Given the 16-day forecast, then every day of next week has weather when the forecast has a verdict for it (next Sunday is at most 13 days ahead). Today and the remaining days of the current week also show it. Past days never do, because the forecast has no past dates.
- **AC11.4** Given the weather request is pending, fails (404, 503, network) or returns a body without a `days` array, then the calendar renders normally with no weather, no error and no credit. Given weather arrives after the calendar, then the icons appear without resetting the weeks loaded or the load-more state.
- **AC11.5** Given the weather `days` isn't empty, then a `.weather-credit` line below the weeks reads `Weather data by Open-Meteo.com (CC BY 4.0)`, with the same links and attributes as 018 AC9.1.
- **AC11.6** Planned sessions are never shown. The page sends no request to `/api/training-plan`, and a future day shows only its date and weather. Test: `HttpTestingController.verify()` after the two expected requests (plus the stubbed bell and sync).

### R12 — Phone layout
- **AC12.1** Below 720 px each `.week` is one column: the summary, then Monday to Sunday, each day tile full width, one per row. At 360 px wide there's no horizontal scroll. Manual check and SCSS review.
- **AC12.2** From 720 px a `.week` is `grid-template-columns: 8.5rem repeat(7, minmax(0, 1fr))` (004's layout), with the summary in the first column. Manual check.
- **AC12.3** In the DOM, `.week-summary` comes before the seven `.day` tiles, which run Monday to Sunday (component test).
- **AC12.4** Card text wraps (`overflow-wrap: anywhere`) and is never clipped. The load-older button and Retry are at least 44 × 44 px.

### R13 — Person switch
- **AC13.1** `/calendar` loads `CalendarShell`, which renders `<app-calendar-page>` inside `@for (person of [store.person()]; track person)`, like `RecoveryShell`. Given the switch is flipped, then the page is recreated: pending requests are cancelled, `GET /api/calendar?weeks=12` and `GET /api/run-weather` are sent with the new `X-Person`, the loading state shows in between, and no week from the previous person is shown at any point. The loaded week count resets to 12.

### R14 — Page states
- **AC14.1** Loading (first load and Retry): `<app-ring-spinner>` and "Loading calendar…" in a `role="status"` region replace the weeks. The header stays usable.
- **AC14.2** Error: for a failed request, or a 200 body that fails `isCalendarResponse`, the page shows "Couldn't load the calendar." and a Retry button (`role="alert"` card, like Recovery). Retry reloads with `weeks=12`.
- **AC14.3** Empty: given no week in the response has a run, then a `.empty` notice "No runs in these weeks." shows above the weeks. The full grid still renders (empty tiles, next week with weather), and so does the load-older button when `hasOlder` is true.
- **AC14.4** Normal: the weeks render per R3–R12.
- **AC14.5** Load-more failure: the current rows stay, "Couldn't load older weeks." shows next to the button (`role="alert"`), and the button is enabled again. Clicking it re-sends the same `weeks` value.
- **AC14.6** The page provides `SyncStore` and calls `start()` on init (the Recovery and Compare pattern). When `dataVersion` goes up, it reloads quietly with the currently loaded week count, without a spinner. A failed quiet reload keeps the current rows. Weather isn't reloaded.

### R15 — Collapse a week
- **AC15.1** The `.week-label` sits in a `<button type="button" class="week-toggle">` with a chevron, at least 44 px tall, with `aria-expanded="true"` by default. Every week starts expanded.
- **AC15.2** Given the toggle is clicked, then `aria-expanded` is `false`, the week's seven `.day` tiles are removed, the chevron points right, and the label, tag and totals (`<dl>`) stay, laid out on one line across the full width at every screen size (on a narrow screen it wraps, keeping each label with its value). Clicking again brings the days back. Other weeks don't change.
- **AC15.3** A collapsed week stays collapsed through a quiet reload (AC14.6) and "Load older weeks". The state isn't stored: a page reload or a person switch shows every week expanded.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 Calendar tab, last 12 weeks, newest on top, Mon–Sun, "load older weeks" | R1, R2 (AC2.1, AC2.2, AC2.5), R3 |
| S2 Day header shows its date, today highlighted | R4 (AC4.1, AC4.2), R2 (AC2.2) |
| S3 Run card: time, km, avg HR, pace, load, zone bar, name; GAP for old Strava runs | R5, R6 |
| S4 Week summary: time, km, load, elevation, Form / Fitness / Fatigue, ramp, zone-mix label | R7, R8, R9 |
| S5 Next week with empty days and weather per day, no planned sessions | R2 (AC2.1, AC2.7), R10, R11 (AC11.3, AC11.6) |
| S6 Phone: days stack one per row | R12 |
| S7 Person switch changes the calendar | R2 (AC2.8), R13 |
| S8 Day with no run visibly empty, not broken | R4 (AC4.3), R14 (AC14.3) |
| Decision 1: zone-mix word from easy / middle / hard with 005 zones | R8, R5 (AC5.5) |
| Decision 2: min/max temperature and wind with direction arrow | R10, R11 (AC11.2) |
| Decision 3: 16-day forecast covers all of next week | R11 (AC11.3) |
| Decision 4: card load = 005 training load | R5 (AC5.4), R7 (AC7.2) |
| Decision 5: current week totals so far, FFF as of today | R7 (AC7.2, AC7.4, AC7.5) |
| Assumption: Monday start, local time | R2 (AC2.2, AC2.3) |
| Assumption: weekly FFF = value at week end | R7 (AC7.4) |
| Assumption: two runs = two cards | R2 (AC2.3), R6 (AC6.1) |
| Assumption: read-only | R6 (AC6.6) |
| Constraint: runs only, no GPS or map | R5 (no coordinates read), Privacy |

## Design

### Data from Strava
None. Strava sync was removed by 021. The old Strava runs (and their per-km splits with `gradeAdjustedSpeed`, from 016) are read from the local SQLite store only. There are no Strava endpoints, scopes, tokens, pagination, 401 or 429 handling in this feature.

### Data from Garmin
None new. The calendar reads only what the existing background sync stored (021): summaries, moving time, HR histograms and splits. It makes no Garmin call, so there's no new rate-limit or token handling. A run whose HR stream or detail is still pending simply shows the missing values as `—` until a later sync fills them (AC14.6 reloads the page).

### Data from Open-Meteo (extended, 018)
- **Endpoint:** the same single `GET https://api.open-meteo.com/v1/forecast`, plus `daily=temperature_2m_min,temperature_2m_max,wind_speed_10m_max,wind_direction_10m_dominant` (AC10.1). There's no key and no pagination.
- **Fields used:** `daily.time` (`"2026-12-14"`), `temperature_2m_min` and `temperature_2m_max` (°C), `wind_speed_10m_max` (km/h, the day's highest hourly mean at 10 m) and `wind_direction_10m_dominant` (degrees, the direction the wind comes from).
- **Caching:** none, as in 018. Each `/api/run-weather` call fetches again, and the calendar page calls it once per open.
- **Errors:** unchanged from 018: network error, timeout, 429, other non-2xx, bad JSON or mismatched arrays → `Unavailable`, with one attempt and no retry. That gives 503 `weather_unavailable`, and the calendar shows no weather (AC11.4). Logs hold only the status code or exception class, never the URL or coordinates.

### Domain model & logic
New package `app.stravadashboard.domain.calendar` (named to stay clear of 004's `trainingplan/BuildCalendarBuilder`):
```kotlin
enum class ZoneMix(val label: String) { BASE("Base"), POLARIZED("Polarized"), PYRAMID("Pyramid"), THRESHOLD("Threshold") }
data class ZoneTime(val easy: Int, val subt: Int, val hard: Int) { val total: Int get() = easy + subt + hard }  // seconds
data class CalendarRun(val run: RunActivity, val pace: SecondsPerKm?, val gap: SecondsPerKm?, val load: Double?, val zoneTime: ZoneTime?)
data class CalendarDay(val date: LocalDate, val isToday: Boolean, val runs: List<CalendarRun>)
data class WeekTotals(val movingTime: Seconds, val distance: Meters, val load: Double?, val elevationGain: Meters?,
                      val fitness: Double?, val fatigue: Double?, val rampPercent: Int?, val rampWarning: Boolean, val zoneMix: ZoneMix?)  // form = fitness − fatigue, rounded in the mapper
enum class WeekKind { NEXT, CURRENT, PAST }
data class CalendarWeek(val weekStart: LocalDate, val kind: WeekKind, val totals: WeekTotals?, val days: List<CalendarDay>)
data class TrainingCalendar(val weeks: List<CalendarWeek>, val hasOlder: Boolean)
```
- **`ZoneMixRule.of(time: ZoneTime): ZoneMix?`** (`ZoneMix.kt`): R8, pure, integer maths. The constants are `BASE_EASY_TENTHS = 9` and `THRESHOLD_SUBT_QUARTERS = 1`, or named equivalents.
- **`CalendarBuilder.build(runs, zones: HrZones?, today, weekCount): TrainingCalendar`** (`CalendarBuilder.kt`), pure:
  - Weeks: `current = WeeklyDistance.weekStartOf(today)`, `oldest = weekStartOf(TrainingLoadCalculator.windowStart(today))`, and `available = WEEKS.between(oldest, current) + 1`. It returns next week (`current + 7`) plus `min(weekCount, available)` weeks going back from `current`, with `hasOlder = weekCount < available`.
  - Runs: `runs.filter { it.isRun }.groupBy { it.localDate }`, each day's runs sorted by `startLocal`.
  - Per run: `pace = CompareCalculator.averagePace(run)`, `gap = gradeAdjustedPace(run.splits)` (AC5.6, private), and `load` and `zoneTime` from `TrainingLoadCalculator.countedHistogram(run)` with `TrimpCalculator.load` and `zones.zoneOf` (AC5.4, AC5.5).
  - Per week: computes `loads = TrainingLoadCalculator.dailyLoads(runs, zones, today)` once, then applies AC7.1–AC7.6. It uses `RampRate.weekRamp` for the load and ramp and `TrainingLoadCalculator.rollingAverage` for fitness and fatigue.
  - Functions stay at 30 lines or fewer, so week totals and run values are separate private functions.
- **`CalendarService(lthr: LthrSetting, runs: RunRepository, clock, zone)`**: `suspend fun get(weeks: Int): TrainingCalendar`. Zones come from `LthrSetting.Valid`, otherwise null (no error, AC7.8). Then it calls `runs.findAll()` and `CalendarBuilder.build`. This is the same config pattern as `TrainingLoadService`.
- **Small visibility changes for reuse (no behaviour change):**
  - `RampRate.weekRamp`: `private` → `internal`.
  - `TrainingLoadCalculator.countedHistogram`: `private` → `internal`.
  - `CompareCalculator` gains `fun elevationGain(run: RunActivity): Meters?`, the expression moved out of `stats()`, which now calls it. `CompareCalculatorTest` passes unchanged.
- **Weather (`domain/weather/RunWeather.kt`):**
  - New `data class DailyWeather(val date: LocalDate, val tempMinC: Double?, val tempMaxC: Double?, val windMaxKmh: Double?, val windFromDeg: Double?)`.
  - `WeatherFetchResult.Success` gains `val days: List<DailyWeather> = emptyList()`.
  - `DayWeather` gains the same four nullable fields, defaulting to null.
  - `runWindowDays(hours, today, daily: List<DailyWeather> = emptyList())` copies the matching date's daily values onto each verdict. Days are still kept or left out by the 018 hourly rule only.
  - `RunWeatherService` passes `forecast.days` at both call sites (home and Valencia).
- **Units and rounding:**
  - metres → km with 1 decimal, half up (`toKmOneDecimal`)
  - pace and GAP in whole s/km (`paceOf`), from m/s and seconds
  - loads, fitness, fatigue and form with 1 decimal (`roundOneDecimal`, as 005)
  - elevation, HR, temperature, wind and degrees as whole numbers half up (`roundHalfUpToInt`)

  All rounding happens in the backend mappers. The frontend only formats.
- **Time zones:** runs bucket by `startLocal` date, weeks are dates (DST-safe), and "today" uses the server zone.

### Persistence
No change. There are no new tables or columns. The endpoint only reads `runs`, `run_hr_histograms` and `run_splits` through `RunRepository.findAll()`. Retention is unchanged (005: 6 months + 41 days), which is why history stops at about 27 weeks (AC2.5).

### Backend API

#### `GET /api/calendar?weeks=<1..52>` (new)
`X-Person` selects the person (019). There's no auth beyond the existing home-network setup, as for every route since 021.

Response 200 (exact field set; example with today 2026-12-09 and `weeks=12`; `days` is cut short here, and in the real response every week has exactly 7):
```json
{
  "hasOlder": true,
  "weeks": [
    {
      "weekStart": "2026-12-14",
      "weekEnd": "2026-12-20",
      "kind": "next",
      "totals": null,
      "days": [
        { "date": "2026-12-14", "isToday": false, "runs": [] },
        { "date": "2026-12-15", "isToday": false, "runs": [] }
      ]
    },
    {
      "weekStart": "2026-12-07",
      "weekEnd": "2026-12-13",
      "kind": "current",
      "totals": {
        "movingTimeSeconds": 5530,
        "distanceKm": 18.0,
        "load": 114.2,
        "elevationGainMeters": 64,
        "fitness": 41.3,
        "fatigue": 52.6,
        "form": -11.3,
        "rampPercent": 12,
        "rampWarning": true,
        "zoneMix": "Pyramid"
      },
      "days": [
        {
          "date": "2026-12-07",
          "isToday": false,
          "runs": [
            {
              "id": 90001,
              "name": "Easy run",
              "movingTimeSeconds": 2520,
              "distanceKm": 8.0,
              "averageHeartRateBpm": 138,
              "paceSecondsPerKm": 315,
              "gapSecondsPerKm": null,
              "load": 42.0,
              "zoneSeconds": { "easy": 2520, "subt": 0, "hard": 0 }
            }
          ]
        },
        {
          "date": "2026-12-08",
          "isToday": false,
          "runs": [
            {
              "id": 90002,
              "name": "Tempo",
              "movingTimeSeconds": 3010,
              "distanceKm": 10.0,
              "averageHeartRateBpm": 152,
              "paceSecondsPerKm": 301,
              "gapSecondsPerKm": null,
              "load": 72.2,
              "zoneSeconds": { "easy": 1800, "subt": 1100, "hard": 110 }
            }
          ]
        },
        { "date": "2026-12-09", "isToday": true, "runs": [] }
      ]
    },
    {
      "weekStart": "2026-09-21",
      "weekEnd": "2026-09-27",
      "kind": "past",
      "totals": {
        "movingTimeSeconds": 620,
        "distanceKm": 2.0,
        "load": 0.0,
        "elevationGainMeters": 31,
        "fitness": 38.0,
        "fatigue": 0.0,
        "form": 38.0,
        "rampPercent": -100,
        "rampWarning": false,
        "zoneMix": null
      },
      "days": [
        {
          "date": "2026-09-22",
          "isToday": false,
          "runs": [
            {
              "id": 12345678901,
              "name": "Hill loop",
              "movingTimeSeconds": 620,
              "distanceKm": 2.0,
              "averageHeartRateBpm": null,
              "paceSecondsPerKm": 310,
              "gapSecondsPerKm": 299,
              "load": null,
              "zoneSeconds": null
            }
          ]
        }
      ]
    }
  ]
}
```
Types (DTO properties have no default values, so null fields are always present):
- `hasOlder`: boolean (AC2.5).
- `weeks`: array, length `min(weeks, available) + 1`, newest first. Its fields:
  - `weekStart`, `weekEnd`: ISO date `YYYY-MM-DD`, Monday and Sunday.
  - `kind`: `"next" | "current" | "past"`. Exactly one `next` (first) and one `current` (second).
  - `totals`: object, or `null` only for `next`. Its fields:
    - `movingTimeSeconds`: int ≥ 0.
    - `distanceKm`: number, 1 decimal.
    - `load`: number, 1 decimal, or null.
    - `elevationGainMeters`: int ≥ 0, or null.
    - `fitness`, `fatigue`: number, 1 decimal, or null.
    - `form`: number, 1 decimal (can be negative), or null.
    - `rampPercent`: int, or null.
    - `rampWarning`: boolean.
    - `zoneMix`: `"Base" | "Polarized" | "Pyramid" | "Threshold"`, or null.
  - `days`: exactly 7, Monday to Sunday. Each day has:
    - `date`: ISO date.
    - `isToday`: boolean.
    - `runs`: array, ascending by start time. Each run has:
      - `id`: integer (Long; Garmin ids exceed 2³¹ but stay below 2⁵³).
      - `name`: string, possibly empty, user-written.
      - `movingTimeSeconds`: int > 0, or null.
      - `distanceKm`: number, 1 decimal, ≥ 0.
      - `averageHeartRateBpm`: int, or null.
      - `paceSecondsPerKm`, `gapSecondsPerKm`: int (s/km), or null.
      - `load`: number, 1 decimal, or null.
      - `zoneSeconds`: `{ "easy": int, "subt": int, "hard": int }` (seconds), or null.

Errors (`{"error","message"}`):
- 400 `invalid_weeks` "weeks must be a whole number from 1 to 52." (new `ErrorResponse.INVALID_WEEKS`).
- 404 `person_not_configured` (existing).
- 500 `internal_error` (existing StatusPages, which logs the path only).

Files: `api/CalendarDtos.kt` (`CalendarResponse`, `CalendarWeekDto`, `WeekTotalsDto`, `CalendarDayDto`, `CalendarRunDto`, `ZoneSecondsDto`), `api/CalendarMappers.kt` (`TrainingCalendar.toDto()` with all rounding) and `api/CalendarRoutes.kt` (`get("/api/calendar")`, which parses `weeks` with `toIntOrNull()` against `1..52`).

#### `GET /api/run-weather` (extended, 018)
Response 200, where each day gains five fields:
```json
{
  "days": [
    { "date": "2026-12-14", "condition": "rain", "rainMm": 1.2, "tempMinC": 4, "tempMaxC": 11, "windKmh": 18, "windFromDeg": 312, "windFrom": "NW" },
    { "date": "2026-12-15", "condition": "sun", "rainMm": null, "tempMinC": null, "tempMaxC": null, "windKmh": null, "windFromDeg": null, "windFrom": null }
  ]
}
```
- `tempMinC`, `tempMaxC`: int °C, or null.
- `windKmh`: int km/h (daily maximum), or null.
- `windFromDeg`: int 0..359, the direction the wind comes from, or null.
- `windFrom`: `"N" | "NE" | "E" | "SE" | "S" | "SW" | "W" | "NW"`, or null exactly when `windFromDeg` is null.

Errors are unchanged (404 `weather_not_configured`, 503 `weather_unavailable`).

### Frontend (Angular)
- **Route** (`app.routes.ts`): `{ path: 'calendar', loadComponent: () => import('./features/calendar/calendar-shell').then((m) => m.CalendarShell) }`, before `**`.
- **Menu** (`shared/nav-menu/nav-menu.html`): a "Calendar" `routerLink="/calendar"` (same attributes as the others) between Recovery and Compare.
- **`features/calendar/calendar-shell.ts`**: a copy of `RecoveryShell`, keyed on `PersonStore.person()` (AC13.1).
- **`features/calendar/calendar-page.ts|.html|.scss`** (container, OnPush):
  - `providers: [SyncStore]`. The header markup is as in Recovery.
  - State: `state = signal<{kind:'loading'} | {kind:'error'} | {kind:'loaded'; data: CalendarResponse; weeks: number}>`, plus `loadingMore` and `moreFailed` signals.
  - One `Subject<{ weeks: number; mode: 'visible' | 'quiet' | 'more' }>` piped through `switchMap(service.getCalendar(weeks))`, so the latest request wins. Failures are handled per mode (AC14.2, AC14.5, AC14.6).
  - `weather = toSignal(RunWeatherService.getRunWeather()…)`, with failures mapped to `[]` (the `BuildCalendarSection` pattern).
  - `rows = computed(() => calendarRows(data, weather()))`. `WEEKS_STEP = 12`.
  - Template: the states (AC14.1–AC14.4), one `<app-calendar-week [row]>` per row (`track row.weekStart`), the load-older button, and the credit line (the same markup as `BuildCalendarSection`).
- **`features/calendar/calendar-week/calendar-week.ts|.scss`** (presentational, OnPush): `row = input.required<CalendarWeekRow>()`. It renders the `<section class="week">`, `.week-summary` with its `<dl>`, then 7 `.day` tiles with `.day-date`, the today badge, the `.run-card`s with their `.zone-bar`, and `.weather`. It has no outputs. The SCSS reuses 004's grid, tile, today and weather rules (copied into this component and trimmed to the classes used) and the 720 px breakpoint.
- **`features/calendar/calendar.view.ts`** (pure, unit-tested; all text and widths for the template):
  - `calendarRows(data, weather): CalendarWeekRow[]`
  - `weekSummary(week)`: label, tag and `{label, value, warning}[]` (AC9.1–AC9.4)
  - `runCard(run)`: texts per AC6.2 and AC6.3
  - `zoneBar(zoneSeconds)`: segments and `aria-label`, or null (AC6.4)
  - `weatherCell(day)`: condition, label, rain, temperature, wind text, wind label and arrow rotation (AC11.2)
  - `rampText(percent)`

  It reuses `formatShortDate`, `formatDayMonth`, `formatRaceTime`, `formatPace`, `formatOneDecimal` and `formatSignedOneDecimal`.
- **`shared/weather-icon/weather-icon.ts`** (new, presentational): the three condition SVGs moved out of `build-calendar.ts`, with inputs `condition` and `label` (it renders `role="img"` and `aria-label`). It also exports `WEATHER_LABELS`, moved from `plan-view.ts`, which now imports it. `build-calendar.ts` renders `<app-weather-icon [condition] [label]>` in place of its inline SVG. Its output stays identical (same `.weather` wrapper and accessible name), and 004 and 018 tests pass unchanged.
- **Service and TS interfaces:**
  - `core/api/calendar.models.ts`: `WeekKind`, `ZoneMix`, `ZoneSeconds`, `CalendarRun`, `CalendarDay`, `WeekTotals`, `CalendarWeek` and `CalendarResponse`, matching the JSON above field for field. Also `isCalendarResponse(x: unknown)`, a light check: `hasOlder` is a boolean, and `weeks` is an array whose items have a string `weekStart` and an array `days`.
  - `core/api/calendar.service.ts`: `getCalendar(weeks: number): Observable<unknown>` → `GET /api/calendar` with `params: { weeks }`.
  - `core/api/run-weather.models.ts`: `RunWeatherDay` gains `tempMinC: number | null`, `tempMaxC: number | null`, `windKmh: number | null`, `windFromDeg: number | null` and `windFrom: string | null`.
- **States:** loading (AC14.1) · error with Retry (AC14.2) · empty notice with the grid (AC14.3) · normal (AC14.4) · load-more pending and failure (AC3.3, AC14.5) · weather absent (AC11.4).
- **Chart:** none. The zone bar is three CSS flex segments, not ECharts.
- **Tests:** page specs stub the bell (`stubWeeklySummaryBell` pattern, overriding `CalendarPage`) and `SyncStore` (`testing/sync-store-stub.ts`), and use `provideRouter([])` for the nav menu. Fixtures go in `testing/calendar-fixtures.ts`.

### Files expected to change
**Backend (new)**
- `backend/src/main/kotlin/app/stravadashboard/domain/calendar/CalendarModels.kt`, `ZoneMix.kt`, `CalendarBuilder.kt`, `CalendarService.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/CalendarDtos.kt`, `CalendarMappers.kt`, `CalendarRoutes.kt`
- Tests: `backend/src/test/kotlin/app/stravadashboard/domain/calendar/ZoneMixTest.kt`, `CalendarBuilderTest.kt`, and `backend/src/test/kotlin/app/stravadashboard/api/CalendarRoutesTest.kt`

**Backend (edited)**
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt` (+ `calendarRoutes(CalendarService(settings.lthr, runs, clock, zone))`)
- `backend/src/main/kotlin/app/stravadashboard/api/ErrorResponse.kt` (+ `INVALID_WEEKS`)
- `backend/src/main/kotlin/app/stravadashboard/domain/trainingload/RampRate.kt` and `TrainingLoadCalculator.kt` (visibility only)
- `backend/src/main/kotlin/app/stravadashboard/domain/workoutcompare/CompareCalculator.kt` (extract `elevationGain`)
- `backend/src/main/kotlin/app/stravadashboard/weather/OpenMeteoClient.kt` (`daily` parameter and DTO)
- `backend/src/main/kotlin/app/stravadashboard/domain/weather/RunWeather.kt`, `RunWeatherService.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/RunWeatherDtos.kt` (5 fields and compass)
- Tests: `weather/OpenMeteoClientTest.kt` (query parameters, daily pairing, mismatched lengths, missing `daily`), `domain/weather/RunWindowDaysTest.kt`, `domain/weather/RunWeatherServiceTest.kt` (Valencia daily values), `api/RunWeatherRoutesTest.kt` (exact JSON), `api/PersonIsolationTest.kt` (route list)

**Frontend (new)**
- `frontend/src/app/core/api/calendar.models.ts`, `calendar.service.ts`, `calendar.service.spec.ts`
- `frontend/src/app/features/calendar/calendar-shell.ts`, `calendar-shell.spec.ts`
- `frontend/src/app/features/calendar/calendar-page.ts`, `.html`, `.scss`, `calendar-page.spec.ts`
- `frontend/src/app/features/calendar/calendar-week/calendar-week.ts`, `.scss`
- `frontend/src/app/features/calendar/calendar.view.ts`, `calendar.view.spec.ts`
- `frontend/src/app/shared/weather-icon/weather-icon.ts`
- `frontend/src/app/testing/calendar-fixtures.ts`

**Frontend (edited)**
- `frontend/src/app/app.routes.ts`, `frontend/src/app/app.spec.ts` (route test)
- `frontend/src/app/shared/nav-menu/nav-menu.html`, `nav-menu.spec.ts` (five links and active state)
- `frontend/src/app/core/api/run-weather.models.ts`
- `frontend/src/app/features/calendar-like-build/build-calendar/build-calendar.ts` (uses `WeatherIcon`), `plan-view.ts` (imports `WEATHER_LABELS`)
- Fixtures with the new weather fields: `core/api/run-weather.service.spec.ts`, `features/calendar-like-build/plan-sections.spec.ts`, `features/calendar-like-build/build-calendar-section/build-calendar-section.spec.ts`

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities in range | Full grid of empty tiles, the "No runs in these weeks." notice, totals at 0 / 0.0, fitness etc. as computed (0.0 with no history), ramp and zone mix `—` |
| Manual activity (no GPS, no FIT file) | Card with time (Garmin duration) and km. Pace is `— /km` if distance is 0. With no HR there's `— bpm`, `Load —` and no zone bar. No GAP. It adds nothing to elevation |
| Activity without heart rate | Time, km and pace shown. HR `—`, load `—`, no zone bar. Not in the week's load or zone mix (same as 005) |
| HR present but the HR stream isn't fetched yet | `Load —` and no zone bar until a sync stores the histogram. The quiet reload (AC14.6) then fills them. The week load matches 005 at every moment |
| Treadmill run | No elevation (no altitude) and no GAP. Otherwise normal |
| Old Strava run with splits | GAP shown (AC5.6). A Strava run without stored splits (no HR or treadmill at the time) shows no GAP |
| Old Strava run whose detail predates 008 (no moving time) | Time `—` and pace `— /km`. Counts 0 s in the week time |
| Garmin run | Never shows GAP (FIT files carry no grade-adjusted speed) |
| Two runs on one day | Two cards, earliest first |
| Run just after midnight, or UTC date ≠ local date | On its local start date (AC2.3) |
| Week spans a DST change | 7 dates, unaffected (AC2.4) |
| Run whose local date is after server today (travel east of home) | Shown on its local date, even in next week. Its card load is shown, but the week load and FFF leave it out until that date (005's `<= today` rule). Next week still has no totals |
| LTHR unset or invalid for this person | Loads, zone bars, FFF, ramp and zone mix are `—`. Everything else works (AC7.8) |
| Previous week had no load | Ramp `—` |
| The 1–2 oldest weeks | Ramp % is exact. The "light week" check (6-week baseline) sees partly pruned weeks, so a warning there can differ from what 005 showed at the time |
| `weeks` larger than the stored history | Capped at about 27 weeks, `hasOlder: false`, and the button disappears |
| Weather not configured or Open-Meteo down | No weather, no credit, no error. The calendar is unaffected |
| Forecast day missing a 09–11 value | No weather on that day (018 rule), even if temperature and wind exist |
| Forecast day missing temperature or wind | Icon (and rain) only. `.temp` and/or `.wind` are left out |
| Marathon date in the displayed range | Valencia's forecast for that day, including temperature and wind (018 rule) |
| Marina selected but not configured | 404 → error state with Retry |
| Run name blank, or containing markup | `Run`, or the markup shown literally as text |
| Units | m → km (1 decimal), s/km pace and GAP (from m/s), °C and km/h from Open-Meteo, rounded in the backend |

## Privacy
- **Data fields and sensitivity:** per-run average HR and seconds per HR zone, training load, fitness, fatigue and form (derived health data, GDPR Art. 9), run names (user-written, may hint at places), distance, time and pace. Weather is a forecast for the configured home location, unchanged. There are no GPS coordinates, polylines, map tiles or HR series. The zone seconds are 3 totals per run, so the HR series can't be rebuilt from them.
- **Storage and retention:** no new storage. Everything is read from each person's existing SQLite file, with retention unchanged (005: 6 months + 41 days). The browser holds the data in memory only. Neither the loaded week count nor anything else goes to `localStorage` or `sessionStorage`.
- **Scopes:** no Strava scopes. No Garmin call. The Open-Meteo call gains a `daily` parameter only, and carries no personal data beyond the already-configured coordinates.
- **Applicable privacy-check items:**
  - 1 ✅ No new secrets or env vars. Fixtures are invented.
  - 2 ✅ No token or API key involved. Nothing reaches the browser except chart-ready numbers and run names.
  - 3 n/a No token use.
  - 4 n/a No OAuth flow.
  - 5 ✅ No scopes requested.
  - 6 ✅ Nothing new stored. The response holds only what the cards and summary show.
  - 7 ✅ No GPS read or shown. Splits are used for elevation differences and GAP speed only.
  - 8 ✅ No new log lines. Open-Meteo logging stays status or exception class only, never the URL with coordinates.
  - 9 ✅ No client `Logging` plugin added (the `OpenMeteoClient` comment stays true).
  - 10 ✅ Fixed error shapes. The 400 message is fixed text.
  - 11 ⚠ Existing: no session guard since 021, with the app on the home network only. This adds one read endpoint.
  - 12 n/a No cookie change.
  - 13 ✅ Run names are rendered by interpolation only. No `[innerHTML]`, `bypassSecurityTrust*` or ECharts formatter. The wind arrow rotation is a numeric style binding.
  - 14 n/a GET only.
  - 15 ✅ Only the fields the UI uses. Same origin, no CORS.
  - 16 ✅ No new third party. Open-Meteo is the existing one, called by the backend, and the browser only follows the credit links.
  - 17 ✅ Strava-era data is shown only to its owner on the home network.
  - 18 ❌ Existing gap (019, 021): no in-app delete. Delete the person's DB file.
  - 19 n/a
  - 20 ✅ DB backups are already treated as personal data. No change.
  - 21 ✅ Invented fixtures only.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1 | frontend component (NavMenu) | `031 R1 - menu lists Calendar after Recovery and marks it active` |
| AC1.2 | frontend (app routes) | `031 R1 - /calendar shows the Calendar page` |
| AC1.3 | frontend component (CalendarPage) | `R1 - header has menu, title, switch and bell` |
| AC2.1, AC2.2 | backend unit (CalendarBuilder) | `R2 - next week, current week and 11 past weeks, Monday to Sunday` |
| AC2.3 | backend unit | `R2 - runs bucket by local start date and sort by start` |
| AC2.4 | backend unit | `R2 - DST week has seven dates` |
| AC2.5 | backend unit | `R2 - weeks capped at the training load window with hasOlder` |
| AC2.6 | backend route | `R2 - invalid weeks gives 400` |
| AC2.7, AC2.10 | backend unit | `R2 - next week has no totals and empty store gives empty weeks` |
| AC2.8 | backend route (PersonIsolationTest) | `R2 - calendar follows X-Person` (+ route list) |
| AC2.9 | backend route | `R2 - calendar makes no external calls` |
| (contract) | backend route | `R2 - calendar JSON has the exact field set` |
| AC3.1, AC3.2 | frontend component | `R3 - loads 12 weeks and shows load older button` |
| AC3.3 | frontend component | `R3 - load older weeks requests 24 and keeps rows while pending` |
| AC3.4 | frontend component | `R3 - week count is not stored` |
| AC4.1, AC4.2 | frontend component (CalendarWeek) | `R4 - day headers show dates and today is highlighted` |
| AC4.3 | frontend component | `R4 - day without runs renders an empty tile` |
| AC5.1–AC5.3 | backend unit | `R5 - km, moving time, pace and HR per run` |
| AC5.4, AC5.5 | backend unit | `R5 - run load and zone seconds use 005 rules` |
| AC5.6 | backend unit | `R5 - GAP from Strava splits, null for Garmin` |
| AC5.7 | backend route | `R2 - calendar JSON has the exact field set` |
| AC6.1–AC6.3 | frontend view unit + component | `R6 - run card texts and null dashes`, `R6 - two runs give two cards` |
| AC6.4 | frontend view unit | `R6 - zone bar segments and label` |
| AC6.5 | frontend component | `R6 - run name is plain text with Run fallback` |
| AC6.6 | frontend component | `R6 - cards are not interactive` |
| AC7.1, AC7.3, AC7.7 | backend unit | `R7 - week time, km and elevation, empty week zeros` |
| AC7.2, AC7.4, AC7.5 | backend route (same store, two endpoints) | `R7 - week load, FFF and ramp match training load endpoint` |
| AC7.6 | backend unit | `R7 - week zone mix from summed zone seconds` |
| AC7.8 | backend unit + route | `R7 - no LTHR gives null loads and still 200` |
| AC8.1 | backend unit (ZoneMixTest, parameterised) | `R8 - zone mix rule and boundaries` |
| AC9.1–AC9.4 | frontend view unit + component | `R9 - week summary rows, tags and ramp warning`, `R9 - next week has no totals` |
| AC10.1 | backend client (MockEngine) | `R10 - forecast request adds the daily parameter` |
| AC10.2 | backend client | `R10 - daily values paired, mismatched lengths unavailable, missing daily null` |
| AC10.3, AC10.4 | backend unit (mapper) | `R10 - temperature, wind and compass rounding` |
| AC10.5 | backend unit (RunWindowDays, RunWeatherService) | `R10 - 018 verdict rules unchanged and Valencia daily values used` |
| AC10.5 | backend route | `R10 - run weather JSON includes the new fields` |
| AC10.6 | existing 004 and 018 frontend specs pass (fixtures extended) | — |
| AC11.1, AC11.2 | frontend view unit + component | `R11 - weather cell icon, rain, temperature and wind arrow` |
| AC11.3 | frontend component | `R11 - every next-week day with a forecast shows weather, past days never` |
| AC11.4 | frontend component | `R11 - weather failure leaves the calendar without weather or error` |
| AC11.5 | frontend component | `R11 - Open-Meteo credit shown only with weather` |
| AC11.6 | frontend component | `R11 - no training plan request and no sessions` |
| AC12.1, AC12.2, AC12.4 | manual at 360 px and 1280 px + SCSS review | `R12 - days stack on phone, 7 columns on desktop` |
| AC12.3 | frontend component | `R12 - summary precedes Monday to Sunday in the DOM` |
| AC13.1 | frontend component (CalendarShell) | `R13 - flip recreates the calendar for the new person` |
| AC14.1, AC14.2 | frontend component | `R14 - shows loading`, `R14 - shows error with retry` |
| AC14.3 | frontend component | `R14 - empty notice with the grid still shown` |
| AC14.4 | frontend component | `R14 - renders weeks` |
| AC14.5 | frontend component | `R14 - load older failure keeps rows and offers retry` |
| AC14.6 | frontend component | `R14 - reloads quietly with the loaded week count after a sync` |
| AC15.1–AC15.3 | frontend component + manual | `R15 - a week collapses to its summary and expands again, also after a sync`; one-line layout checked by hand |
| (service) | frontend service | `R2 - getCalendar calls GET /api/calendar with weeks` |

## Out of scope
- Rides or other sports (the app stores runs only).
- kcal, body weight, power, the map icon and the max-HR heart.
- Planned sessions from the plan CSV (004) on any day.
- Clickable cards or a run detail page.
- Editing, adding or moving workouts.
- Translated labels.
- History older than the stored 6-month training load window.
- Any change to how load, fitness, fatigue, form, ramp or the 09:00–11:00 condition are computed.

## Suggested follow-ups
- A zone bar or easy / subT / hard percentages in the week summary, so the zone-mix word can be checked at a glance.
- Per-run elevation on the card.
- Run-window (09:00–11:00) wind instead of the daily maximum.
- Keep the loaded week count when flipping the person (lift it into the shell).
- Planned sessions overlay on future days, if 004's plan should ever appear here.
- In-app "delete my data" (privacy item 18).

## Risks & decisions to confirm
- **Zone-mix cut-offs (please confirm):** Base needs at least 90 % easy, Polarized means hard > subT, Threshold means subT is at least 25 % (and ≥ hard), and everything else is Pyramid (easy > subT ≥ hard). The intent's "Threshold = middle is the biggest share after easy" overlapped with Pyramid's "easy > middle > hard", so a 25 % subT threshold separates them. A week dominated by hard time reads "Polarized", because there are only four words.
- **Weather is daily, not the run window (please confirm):** temperature is the day's min / max, and wind is the day's highest hourly speed with the dominant direction, worded "Wind up to 18 km/h from NW". The icon and rain stay 018's 09:00–11:00 window. Run-window wind would need hourly wind and direction averaging, which is more code.
- **Weather also on today and the rest of this week:** the intent asks for next week. The forecast starts today, so showing every covered day is simpler than filtering, and it fills today to Sunday too. Filter to next week only if you'd rather keep the current week clean.
- **Elevation is approximate:** it uses 025's rule (the sum of positive per-km net elevation differences), which is lower than Garmin's total ascent on rolling routes. Runs without splits (treadmill, manual, no detail yet) add nothing, and a week with no known value shows `—`.
- **History stops at about 27 weeks:** runs older than 6 months + 41 days are pruned (005), so "Load older weeks" goes 12 → 24 → 27 and then disappears.
- **One decimal for loads and FFF:** this matches the 005 card and makes the current week equal `/api/training-load`. intervals.icu shows whole numbers.
- **Current-week ramp is 005's "week so far vs full last week":** early in the week it reads strongly negative (for example −80 % on a Monday), exactly as the 005 card does.
- **The Calendar page starts the background sync** like Recovery and Compare (it provides `SyncStore`), so a direct visit gets fresh runs. It shows no banner.
- **Small changes to existing features:** the 004 weather SVG moves into a shared `WeatherIcon` with identical output, `/api/run-weather` gains additive fields (018's exact-parameter and exact-JSON tests are updated), and three visibility tweaks in 005 / 025 code carry no behaviour change.
- **Menu position:** "Calendar" goes between Recovery and Compare. Say if you want it elsewhere.
- **Week totals with pending details:** a run whose moving time isn't stored yet counts 0 s in the week time until its detail arrives.
