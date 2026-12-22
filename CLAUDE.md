# CLAUDE.md — Project Handoff & Engineering Notes

**Current Version:** `v1.52.2.10` (codename `bluebird`)  
**Repo:** `yadielglz/glz-tv`

## 1. Repository Layout
- **`app/`** — Android TV / Google TV & Android Mobile app (Jetpack Compose, Kotlin).
- **`glzhub/`** — Cloudflare Worker backend (`src/index.ts`, `src/web-tv.ts`, `src/roku-guide.ts`), Admin Hub (`public/index.html`, `public/app.js`, `public/sw.js`), and Web TV (`public/tv/index.html`, `public/tv/tv.js`, `public/tv/tv.css`).
- **`roku/`** — Roku BrightScript channel (`manifest`).
- **`appletv/`** — tvOS SwiftUI app (`project.yml`, `Sources/App/AppState.swift`).
- **`scripts/build-master-epg.mjs`** — Multi-source XMLTV merger that builds `glz-master-epg.xml.gz` (published via `.github/workflows/epg-refresh.yml`).
- **`BLUEBIRD.md`** — Canonical design & architecture spec for the `1.52.x` (`bluebird`) visual grammar.

## 2. Recent Changes (`v1.52.2.10`)
1. **Flights Ticker (Zero-Key Open Source + Airline Logos):**
   - **Overhead:** `adsb.lol` + `adsbdb.com` (free, no key).
   - **Notable Airport Statuses & Board:** Added free **FAA NAS Status** (`https://nasstatus.faa.gov/api/airport-events`) for Ground Stops, Ground Delay Programs, Departure/Arrival Delays, and Closures, plus free **`adsb.lol` airport departures/arrivals** (`fetchFreeAirportBoard` around known IATA coordinates in `AIRPORT_COORDS`) when `AERODATABOX_API_KEY` is unset. `AeroDataBox` remains supported when `AERODATABOX_API_KEY` is configured.
   - **Airline Logos:** `TickerFlight` now includes `airlineIata` and `airlineLogo` (`https://www.gstatic.com/flights/airline_logos/70px/{IATA}.png`), resolved from `adsbdb`, flight number prefix, or `ICAO_TO_IATA` in `glzhub/src/web-tv.ts`, and rendered in both Web TV (`tv.js` / `tv.css`) and Android TV (`DtvSportsTickerBar.kt` via Coil `AsyncImage`).
2. **EPG Timezone Sync Reinforcement:**
   - `scripts/build-master-epg.mjs`: `parseXmltvStampMs` now handles `[+-]HH:MM`, `[+-]HH`, `Z`, `UTC`, `GMT`, and `compactProgrammeXml` normalizes every `<programme>` `start`/`stop` to canonical `YYYYMMDDHHmmss +0000` UTC.
   - `glzhub/public/tv/tv.js`: Fixed `parseXmltvDate` (previously `[+-]\d{4}` failed on colon offsets like `-05:00` and fell back to `Z`). Also syncs `state.siteTimeZone` from Open-Meteo (`timezone=auto`) and passes it to `formatSlotTime()`.
   - `app/src/main/java/com/glztv/app/ui/theme/DirecTvChrome.kt` & `WeatherRepository.kt`: Added `GlzTimeZoneSync` so `formatDtvCompactTime()` never caches a stale startup `TimeZone.getDefault()` and automatically aligns with the site's Open-Meteo `timezone` when available.
   - `glzhub/src/index.ts`: `performAutoEpgPublishSweep` now automatically calls `pushDevicesForOwner(env, ownerId)` for every owner whose guide was published or relinked, bumping `config_version` and `force_refresh_token` so TVs pull fresh guides without manual "Sync All".

## 3. Version Bump Checklist
When bumping `1.52.x.y`, update all of these together:
- `app/build.gradle` (`versionCode` integer + `versionName`)
- `roku/manifest` (`glz_version`)
- `appletv/project.yml` (`MARKETING_VERSION`) and `appletv/Sources/App/AppState.swift`
- `glzhub/public/index.html`, `glzhub/public/app.js`, `glzhub/public/sw.js` (`CACHE_NAME` + asset URLs), `glzhub/public/tv/index.html` (`?v=...`)
- `glzhub/tests/web-tv.test.mjs` (cache-busting assertion)
- `README.md`

## 4. Verification Commands
- **GLZ Hub & Web TV:** `cd glzhub && npm test && npm run check`
- **Android Unit Tests:** `./gradlew testDebugUnitTest`
- **Note:** After deploying `scripts/build-master-epg.mjs` changes, trigger or wait for `.github/workflows/epg-refresh.yml` so `glz-master-epg.xml.gz` regenerates with normalized `+0000` timestamps.
