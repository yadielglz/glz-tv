<p align="center">
  <img src="glzhub/public/assets/glztv_logo_horizontal.png" alt="GLZ TV" width="420" />
</p>

<h3 align="center">Multi-Platform Cable-Style Live TV, On-Demand, Sports, Radio & Cloud-Synced Streaming Ecosystem</h3>

<p align="center">
  <a href="https://github.com/yadielglz/glz-tv/releases"><img src="https://img.shields.io/github/v/release/yadielglz/glz-tv?label=Latest%20Release&color=00A8E8&style=for-the-badge" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Android%20TV%20%26%20Mobile-Kotlin%20%2F%20Compose-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android TV & Mobile" />
  <img src="https://img.shields.io/badge/Apple%20TV-tvOS%2016%2B%20SwiftUI-000000?style=for-the-badge&logo=appletv&logoColor=white" alt="Apple TV" />
  <img src="https://img.shields.io/badge/Roku-BrightScript-662D91?style=for-the-badge&logo=roku&logoColor=white" alt="Roku" />
  <img src="https://img.shields.io/badge/Web%20TV%20%26%20Hub-Cloudflare%20Workers-F38020?style=for-the-badge&logo=cloudflare&logoColor=white" alt="Web TV & GLZ Hub" />
</p>

---

**GLZ TV** is a complete subscriber streaming ecosystem built for living-room televisions, phones, tablets, and web browsers—powered by **GLZ Hub**, a Cloudflare Workers + Supabase + R2 control plane that centrally manages playlists, multi-source XMLTV guides, movies, radio, live sports events, devices, and cross-device cloud sync.

## Platform Ecosystem

| Platform | Tech Stack | Distribution | Live URL / Docs |
|---|---|---|---|
| **Android TV / Google TV** | Kotlin, Jetpack Compose, Media3 (ExoPlayer) | Signed APK + In-App Auto-Updater | [GitHub Releases](https://github.com/yadielglz/glz-tv/releases) |
| **Android Mobile (`-mob`)** | Kotlin, Touch Player & Adaptive Mobile UI | Signed APK + In-App Auto-Updater | [GitHub Releases](https://github.com/yadielglz/glz-tv/releases) |
| **Apple TV (`tvOS 16+`)** | Native SwiftUI + AVKit + Apple tvOS HIG Glass | Unsigned arm64 `.ipa` (Sideloadly / Xcode) | [`appletv/README.md`](appletv/README.md) |
| **Roku OS** | Native BrightScript + SceneGraph | Sideloadable `.zip` package | [`roku/README.md`](roku/README.md) |
| **Samsung TV (2022 or newer)** | Tizen web app around Web TV | Sideloadable `.wgt` package | [`samsung/README.md`](samsung/README.md) |
| **Web TV & Mobile PWA** | Responsive Web App + HLS.js + Native HLS | Instant browser & iOS/Android PWA | [`tv.glztech.com`](https://tv.glztech.com) |
| **GLZ Hub Control Plane** | Cloudflare Workers, Supabase, Cloudflare R2 | Managed Admin Portal & API | [`glzhub/README.md`](glzhub/README.md) |

---

## Core Viewer Features

### Continuous Live TV Playback (Zero-Interrupt Architecture)
- **Never Kills Active Live Video**: Backing out of fullscreen Live TV transitions seamlessly without dropping or re-buffering the stream:
  - **Guide Tab**: Translucent EPG floats over full-screen live video.
  - **Home Tab**: Live video renders inside the full-bleed Cinema Hero preview.
  - **Other Tabs (Movies, Sports, Radio, Weather, Settings)**: Live video docks into a floating corner **Mini-Player (PiP)** with Expand, Mute, and Close controls.
- **Full On-Screen Display (OSD) & Remote Controls**:
  - Instant channel surfing (`CH+` / `CH−`), **Last Channel** recall, and a slide-in **Quick Channels** drawer over live video.
  - **Audio Track & Closed Captions / Subtitles** language pickers.
  - **Aspect Ratio** cycling (`Fit`, `Fill`, `Stretch`), **Sleep Timer** (`15m / 30m / 60m / 90m / 120m` with live countdown), and configurable OSD auto-hide.
  - **Stream Auto-Reconnect & Buffering Watchdog**: Automatically recovers from stalled or dropped HLS/MP4 streams with bounded backoff retries.

### DirecTV-Style Color-Coded EPG & Time-Grid
- **Horizontal Multi-Hour Time-Grid + Compact List Toggle**: Scrollable 30-minute timeline blocks with focus-follows-selection detail banners, show artwork, and live progress indicators.
- **Category Color Coding & Broadcast Badges**: Visual accents for **Sports**, **Movies**, **News**, **Kids**, and **Entertainment**, plus `LIVE`, `NEW`, `HD`, and `4K` pills.
- **One-Click Reminders**: Tune immediately on airing programmes or click any upcoming programme to schedule a cloud-synced **Show Reminder** (triggers a `"Starting Now"` Watch banner across your devices).
- **Resilient Two-Layer EPG Loading**: Server-projected guide endpoints plus native on-device `.xml` / `.xml.gz` XMLTV streaming fallback with multi-tier channel matching (`tvg-id`, case-insensitive IDs, display names, and normalized core names).

### On-Demand Movies & TV Series
- **Cinema Hero Spotlight & Genre Rails**: Full-bleed backdrop spotlight, **Continue Watching**, **Recently Added**, and automatic **Genre** rails.
- **Automatic TV Series Grouping**: Parses `S01E01` and `Season X Episode Y` titles into grouped TV Series cards with season tabs and episode selectors.
- **HLS & Progressive MP4 Support**: Smooth playback for `.m3u8` and direct `.mp4` streams with resume-position tracking and **Restart from Beginning**.

### Cross-Device Subscriber Cloud Sync
- Automatically synchronizes across **Android TV, Android Mobile, Apple TV, Roku, and Web TV (`tv.glztech.com`)**:
  - **Favorites (`★`)**
  - **Continue Watching / VOD Resume Progress** (auto-clears at ≥94% watched)
  - **Upcoming Show Reminders**

### Live Sports, Live Events, Radio, Weather & Ambient Mode
- **Live Sports Scoreboard**: Real-time ESPN scoreboards across **NBA, NFL, MLB, NHL, NCAAF, NCAAB, MLS, EPL, and UCL** with **Direct-to-Channel** tuning matched to your active lineup.
- **Live Event Channels**: Dedicated **Live Events** rail surfacing scheduled sports/PPV broadcasts from GLZ Hub.
- **Background Live Radio**: Stream curated radio stations with continuous audio across tabs and a persistent floating **Mini-Radio Bar**.
- **Local Weather & Ambient Screensaver**: Open-Meteo current conditions + 5-day forecast, compact top-bar clock & weather pill, and an optional idle **Ambient Screensaver** with anti-burn-in drift.

---

## GLZ Hub Management & Automation

Built on Cloudflare Workers, Supabase PostgreSQL, and Cloudflare R2 ([`glzhub/README.md`](glzhub/README.md)):

- **Device & Web Viewer Fleet Control**:
  - Zero-password `GLZ-XXXXXX` device pairing requiring an explicit TV playlist assignment (no blank/accidental default lineups).
  - Manage dedicated **Web Viewers** (`tv.glztech.com`) with per-viewer playlist assignment, forced settings overrides, and remote refresh.
  - Real-time heartbeats, remote **Push to Fleet** config/playlist sync, and remote command dispatch.
- **Playlist Studio & Channel Pool**:
  - Full M3U import/export, drag-and-drop channel ordering, channel number sorting, duplicate playlist cloning, and batch **"Add from Another Playlist"** or **"Add from Big Source Channel Pool"**.
- **Smart Multi-Source EPG Engine & Automatic Publishing**:
  - Filters multi-megabyte gzipped Big EPG feeds down to only your playlist's channels, normalizes mismatched callsign/long `tvg-id` formats, prefers US East feeds, and stores lightweight per-playlist guides in R2.
  - **Automatic EPG Publishing Across All Playlists**: Automatically clones or rebuilds EPG on playlist duplication, channel adds/edits/imports, playlist pushes, a **5-minute scheduled cron sweep**, and a one-click **"Publish EPG for All Playlists"** admin action.
- **Live Events Auto-Ingest & Stream Health Checks**: 15-minute cron checks active live event feeds against ESPN schedules and verifies stream availability.
- **Built-in Web Live Player & Google Cast**: Stream any managed playlist in the Hub browser with HLS/MP4 playback, live caption switching, and Chromecast / Google TV casting.
- **TMDB Movie Catalog**: Search TMDB metadata (posters, backdrops, runtime, genres, synopsis) and publish movies/series to every paired platform.

---

## Unified Versioning & Automated Releases

All platforms follow a single synchronized version number (`v<year>.<month>.<week>.<version>`, for example `v2.01.01.04`; the version goes up by 2), with Android Mobile using the **`-mob`** suffix in the app itself. One GitHub release holds every platform's file:

- **TV, Roku, Apple TV, Web TV & GLZ Hub**: `v2.01.01.04` (codename **`caribe`**; design notes in [`CLAUDE.md`](CLAUDE.md), the ticker follows [`BLUEBIRD.md`](BLUEBIRD.md))
  - `GLZ-TV-2.01.01.04.apk` + `.sha256` (Signed Android TV APK)
  - `Glz-TV-Roku-2.01.01.04.zip` + `.sha256` (Roku package)
  - `GlzTV-tvOS-v2.01.01.04-unsigned.ipa` (Apple TV tvOS IPA)
  - `GLZ-TV-Mobile-2.01.01.04.apk` + `.sha256` (Signed Android Mobile APK)

Pushing tags automatically runs [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) and [`.github/workflows/appletv-build.yml`](.github/workflows/appletv-build.yml) to build, test, sign, and publish all artifacts to [GitHub Releases](https://github.com/yadielglz/glz-tv/releases).

---

## Building From Source

### Android TV & Android Mobile
```bash
# Android TV debug build
./gradlew assembleDebug

# Android Mobile build
./gradlew assembleDebug -PmobileBuild=true

# Run unit tests
./gradlew :app:testDebugUnitTest
```

### Apple TV (tvOS 16+)
```bash
cd appletv/Packages/GlzTVCore && swift test --parallel
cd ../.. && brew install xcodegen && xcodegen generate && open GlzTV.xcodeproj
```
See [`appletv/README.md`](appletv/README.md) for Sideloadly wireless `.ipa` installation steps.

### Roku
```bash
cd roku && npm ci && npm test && npm run build
```
See [`roku/README.md`](roku/README.md) for Developer Mode sideloading instructions.

### Samsung TV
```bash
bash samsung/build.sh
```
See [`samsung/README.md`](samsung/README.md) for installing it on a TV.

### GLZ Hub & Web TV
```bash
cd glzhub && npm install && npm run check && npm test
```
See [`glzhub/README.md`](glzhub/README.md) for Supabase migrations, Cloudflare R2 setup, and Worker deployment.

---

## Notice & Licensing

**All Rights Reserved — No License Granted.**

This is a **personal project** hosted publicly solely for ease of access, automated builds, and personal device distribution. No open-source license is granted at this time; permission to use, copy, modify, redistribute, or publish this software or its assets is not granted without explicit written permission from the author.

Only use playlists, EPG sources, and streams that you are authorized to access.
