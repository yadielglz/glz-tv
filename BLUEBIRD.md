# Bluebird Design System (`1.52.x`–`1.53.x`)

> **Since `v1.53.3.50` (`caribe`) this no longer describes Android TV**, which has its own look (see CLAUDE.md, "Android TV look"). Web TV followed in `v1.53.3.55`, GLZ Hub and the phone app in `v1.53.4.10`. It still applies to the ticker.

**Codename:** `bluebird` (`BuildConfig.CODENAME` on Android)  
**Introduced:** `v1.52.1.10` (Ticker v2, top-bar `LIVE` tab, OSD `LIVE` badge & time left)  
**Completed:** `v1.52.1.20` (Bottom-docked OSD deck, Home redesign, shared badge kit, Web TV parity, `Show Flights` toggles)

Bluebird is GLZ TV's broadcast-inspired visual grammar across **Android TV / Google TV**, **Web TV (`tv.glztech.com`)**, and **GLZ Hub**.

---

## 1. Visual Grammar

- **Zero pills:** Every badge, action button, tab, and card uses squared corners (`2 dp`–`4 dp`). No `999px` capsules.
- **Cell-based navigation & actions:** Primary controls and tabs are full-height cells separated by `1 dp` hairlines (`#2E343E` / `#2B3038`). Active and D-pad focused cells use a `#000000` / `#05070A` surface with a **`3.5 dp` electric-blue bottom bar (`#1990FF`)**.
- **10-foot non-scrollable hierarchy:** Home and Live playback overlays fit cleanly within 720p/1080p TV overscan bounds without vertical scrolling.

### Core Colors

| Token | Value | Usage |
| --- | --- | --- |
| Screen Background | `#06080B` | Root canvas |
| Card Surface | `#0C1017` | Score cards, channel tiles, Continue Watching |
| Card Border | `#282E38` | Default `1 dp` card hairline |
| Divider | `#2B3038` / `#2E343E` | Section & strip hairlines |
| Electric Blue | `#1990FF` | Focus/active bottom bar, progress fill |
| Electric Blue Soft | `#4DA8FF` | Eyebrows, channel numbers, live-clock text |
| Live Red | `#DC2626` | `LIVE` badges, live count badges |
| Lead Score Yellow | `#FFD43B` | Winning/leading tabular score |
| Amber / Moderate | `#FFB020` | Traffic delay/moderate, `NEW`, `DELAYED` |
| Flight Teal | `#14B8A6` / `#5EEAD4` | `FLIGHTS` ticker category & icons |
| OK Green | `#34D399` | Clear traffic, `ON TIME` flight status |
| Primary / Secondary / Muted Text | `#E4E8EE` / `#8A929E` / `#636B77` | Hierarchy |

### Typography

- **Display / Data / Badges / Scores:** `Barlow Condensed` (`Bold` / `ExtraBold` / `Black`)
- **Tabular Scores:** `fontFeatureSettings = "tnum"` (Android) / `font-variant-numeric: tabular-nums` (Web) so digits never jitter on score updates.
- **Leading vs. Trailing:** Leading team/score is white + `#FFD43B`; trailing team/score dims to `#8A929E`.

---

## 2. Shared Badge & Button Kit

### Badges (`DtvBadge` / `.tk-badge`)

Promoted from Ticker v2 into [`DirecTvChrome.kt`](app/src/main/java/com/glztv/app/ui/theme/DirecTvChrome.kt) and reused across **Ticker v2**, **OSD**, **Home**, **Guide**, **Sports**, **Mini EPG**, and **Web TV** (`glzhub/public/tv/tv.css`).

- **Geometry:** `22 dp` default height (`20 dp` compact option in headers/cards), `4 dp` corner radius, `8 dp` horizontal padding, `Barlow Condensed 14 sp ExtraBold` (`12 sp` when `< 21 dp`), `includeFontPadding = false`.
- **Styles (`DtvBadgeStyle`):**
  - `Filled` — solid background (auto dark ink on light fills like yellow/amber).
  - `Tint` — `16%` alpha translucent fill with full-saturation foreground ink (e.g., live clock pill `#1990FF`, category tag, `RAIN %`).
  - `Outline` — `1 dp` `#4A525E` border with `#C9D1DC` ink (e.g., broadcast network `CBS`/`ESPN`, airport IATA `ATL`/`MCO`, `HD` spec).

### Squared Cell Buttons (`DtvCellButton` / `.bb-cell-btn`)

- `40 dp` height (`36 dp` compact), `2 dp` corner radius, `#10151E` default fill, `#2B3038` border.
- Focused or `activeBar = true`: `#05070A` fill, `#FFFFFF` label, and `3.5 dp` `#1990FF` bottom bar.

---

## 3. Unified Bottom Broadcast Deck

In Live TV fullscreen playback, overlays stack flush at the bottom of the screen so the viewer's eyes never bounce between top and bottom:

```
┌────────────────────────────────────────────────────────────────────┐
│  [Upward-Expanding Program Info Drawer]   (when "Info" is toggled) │
├────────────────────────────────────────────────────────────────────┤
│  [Logo] 206 ESPN HD  │ [LIVE] Show Title      │ [Bug]  2:47p       │
│                      │ 1:00p - 4:30p, HD, CC  │        Sun 12/20   │
│                      │ ▓▓▓▓▓▓░░░░░  1h 18m left                    │
├────────┬───────┬──────┬───────┬──────┬────────────┬──────────┬─────┤
│ Guide  │ Info  │  CC  │ Audio │ Apps │ Multi-View │ Favorite │Sleep│
├────────┴───────┴──────┴───────┴──────┴────────────┴──────────┴─────┤
│ GlzTV │ 2:47 PM 78° │ SPORTS ⟩ NFL ⟩ • LIVE │ BUF 24 – 17 MIA ... │
└────────────────────────────────────────────────────────────────────┘
```

- **Default OSD focus:** `Guide` (tab index 0).
- **Upward `Info` drawer:** Expands upward (`Alignment.Bottom`) above the Channel Banner so the 8-tab strip and Ticker remain locked in place.
- **Closed-caption clearance:** `VideoPlayer` applies `captionBottomPadding` directly to `PlayerView.subtitleView` and sidecar caption boxes (`184 dp` OSD+Ticker, `140 dp` OSD, `210 dp` Mini EPG, `52 dp` Ticker).
- **Escape & Surf:** `DPAD_UP` / `BACK` closes OSD. When OSD is closed, `UP`/`DOWN` and `CH+`/`CH-` open the 3-row 2-hour `DtvMiniEpgBar` (replacing the retired bottom `DtvChannelSurfBar` mount on Android TV).

---

## 4. Home Dashboard

Non-scrollable 2-band layout on Android TV (`GoogleTvHomeScreen.kt`) and matching responsive layout on Web TV (`#view-home`):

- **Top Bar:** Shared `DtvTopCommandBar` with squared active/focus cells: Home, Guide, Sports, Movies, Apps, then the `• LIVE XXX` tab while a channel plays in the mini player. Right side: Update (only when there is one), temperature (opens Weather), clock, Settings.
- **Band 1 — Hero:**
  - **Left:** `ON NOW · CH XXX` eyebrow (`#4DA8FF`), bold condensed show title (enriched cleanly via `SportsChannelMatcher.findMatchingGameForChannel`), metadata line (`Channel · Time – Time · Clock, Score`), and squared `DtvCellButton` actions: **`Watch live` | `Multi-View`**.
  - **Right:** Framed `16:9` **`LIVE PREVIEW`** video card with corner `LIVE` badge (no horizontal gradient fade obscuring sports scorebugs), clickable/focusable to enter fullscreen Live TV. Falls back to Property Backdrop + local Weather when no preview channel is active or Radio is playing.
- **Band 2 — 2-Column Lower Deck (`44%` / `56%`):**
  - **Left (`LIVE SCORES`):** Header with red `N LIVE` badge + bordered league filter dropdown (`All leagues ▾` across broadcast-ordered leagues). Up to 3 single-row score cards (`[Logo] AWAY 24 – 17 HOME [Logo]` | `[Q3 8:42]` `CH 206 ▸`) plus a compact **`Next:`** upcoming game footer row.
  - **Right (`MY CHANNELS` + `CONTINUE WATCHING`):** Always shows a `2×3` grid of compact 2-line channel tiles (`206 ESPN` / current programme; slot 6 displays **GLZ Radio** `900` when radio stations exist), plus a 3-column **`CONTINUE WATCHING`** row (title + blue progress bar).

---

## 5. Ticker (`48 dp` strip; `56 px` on 1080p Web TV)

- **Order:** each section once per loop, complete and with its own intro: any section with an alert → leagues with live games → `NEWS` (Local, National, PR when the lineup has PR channels) → `WEATHER` (now + one 5-day slide) → `TRAFFIC` (travel times, incidents with OpenStreetMap Americana shields) → `FLIGHTS` (overhead via `adsb.lol` + `adsbdb`, airport board via FAA NAS / `adsb.lol` / optional `AeroDataBox`) → the other leagues.
- **Section bumper**: a change of section wipes the new color across the whole bar behind a white slanted edge, holds the name in big letters, then folds back into the ribbon. Only section changes get one.
- **One item at a time**: it slides in, stands still beside the ribbon to be read (3 to 4.5 s by length), and the next pushes it out. One that doesn't fit scrolls to its end first. Traffic's ribbon shows the city and the road sign.
- **One pinned ribbon** in two parts: the section, then its sub-section in a darker shade tucked under it (`NFL│LIVE`, `NEWS│LOCAL`, `WEATHER│5-DAY`; red for `BREAKING` and `ALERT`). It always says what the item beside it is, so the item doesn't repeat it.
- **One data line** at `18 sp` (`23 px` at 1080p on the web). Drop details before shrinking type.
- **Brand block** (logo, clock, weather) only where there is no top bar, i.e. over fullscreen video.
- **Motion:** items slide in from the right; only long ones scroll (`90 dp/s`; `180 px/s` at 1080p on the web). Nothing pages or slides up.
- **Line-art weather icons:** Consistent SVG/vector icons across TVs and browsers instead of platform emoji.

### Settings & Hub Controls

| Setting | Android Pref / Field | Web TV Pref | GLZ Hub Field |
| --- | --- | --- | --- |
| Flights section on/off | `ticker_show_flights` / `showFlights` | `showFlights` | `web_viewers.viewer_settings.showFlights` |
| News section on/off | `ticker_show_news` / `showNews` | `showNews` | `web_viewers.viewer_settings.showNews` |
| Per-location flights | Hub `/api/v1/devices/ticker` | `/api/v1/web/flights` | `sites.flights_enabled`, `sites.flight_airport` (IATA), `sites.flight_radius_nm` |
| Airport board API key | Server-side only | Server-side only | `AERODATABOX_API_KEY` (optional Worker secret) |

---

## 6. Reference Screenshots & Key Files

- Android Theme / Primitives: [`app/src/main/java/com/glztv/app/ui/theme/DirecTvChrome.kt`](app/src/main/java/com/glztv/app/ui/theme/DirecTvChrome.kt)
- Android Ticker v2: [`app/src/main/java/com/glztv/app/ui/components/DtvSportsTickerBar.kt`](app/src/main/java/com/glztv/app/ui/components/DtvSportsTickerBar.kt)
- Android Bottom-Docked OSD: [`app/src/main/java/com/glztv/app/ui/screens/GoogleTvPlayerOsd.kt`](app/src/main/java/com/glztv/app/ui/screens/GoogleTvPlayerOsd.kt)
- Android Home Dashboard: [`app/src/main/java/com/glztv/app/ui/screens/GoogleTvHomeScreen.kt`](app/src/main/java/com/glztv/app/ui/screens/GoogleTvHomeScreen.kt)
- Android Player Integration & Caption Clearance: [`app/src/main/java/com/glztv/app/MainActivity.kt`](app/src/main/java/com/glztv/app/MainActivity.kt)
- Web TV Shell / Logic / Styles: [`glzhub/public/tv/index.html`](glzhub/public/tv/index.html), [`glzhub/public/tv/tv.js`](glzhub/public/tv/tv.js), [`glzhub/public/tv/tv.css`](glzhub/public/tv/tv.css)
- GLZ Hub Viewer Settings: [`glzhub/src/web-tv.ts`](glzhub/src/web-tv.ts), [`glzhub/public/index.html`](glzhub/public/index.html), [`glzhub/public/app.js`](glzhub/public/app.js)
