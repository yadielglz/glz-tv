# GLZ TV for Apple TV (tvOS 16+)

Native SwiftUI + AVKit Apple TV client for the GLZ TV & GLZ Hub subscriber ecosystem, designed around Apple tvOS Human Interface Guidelines with frosted-glass depth and full Living-Room OSD parity.

## Features

- **GLZ Hub Pairing & 30s Remote Push Sync**: Displays a `GLZ-XXXXXX` pairing code, pairs at `glzhub.glztech.com/pair` with your chosen TV playlist, stores credentials securely in the tvOS Keychain, and silently applies remote GLZ Hub playlist/EPG/settings pushes and commands without interrupting playback.
- **Continuous Live Playback**: Backing out of fullscreen Live TV never kills the stream:
  - **Guide**: Translucent EPG over full-screen live video.
  - **Home**: Live video preview inside the full-bleed Cinema Hero.
  - **Other Tabs**: Floating bottom-right corner Mini-Player (PiP) with Expand, Mute, and Close controls.
- **DirecTV-Style Horizontal EPG Time-Grid + Compact List**: 3-hour scrollable horizontal grid (`◀ −2h` / `Now` / `+2h ▶`) with category color coding, `LIVE` / `NEW` / `HD` / `4K` badges, focus-follows-selection detail banner, direct tuning on airing shows, direct Reminder toggling on future shows, and a one-tap **Grid / List** toggle.
- **Two-Layer Resilient EPG Engine**: Instant server-projected Now/Next summaries plus background native `.xml` / `.xml.gz` XMLTV streaming with `zlib` decompression and multi-tier channel matching.
- **Full Apple-Glass OSD & Siri Remote Controls**:
  - Hidden-OSD Siri Remote **Up/Down** channel surfing with a brief glass surf banner.
  - **Quick Channels** slide-in drawer, **Last Channel** recall, **Audio & Subtitles** track picker (`AVMediaSelectionGroup`), **Aspect Ratio** (`Fit / Fill / Stretch`), **Sleep Timer** (`15m–120m` with live countdown), and a 3× **Auto-Reconnect & Buffering Watchdog**.
- **Movies & TV Series**: Cinema Hero spotlight, Genre rails, TV Series season/episode grouping, and cloud-synced Continue Watching.
- **Cross-Device Cloud Sync**: Syncs Favorites, Continue Watching, and Show Reminders across Android TV, Android Mobile, Apple TV, Roku, and Web TV (`tv.glztech.com`).
- **Expanded Sports, Radio, Weather & Ambient Mode**: Live ESPN scoreboards (**NBA, NFL, MLB, NHL, NCAAF, NCAAB, MLS, EPL, UCL**) + dedicated **Live Event Channels** rail, background Live Radio with a floating **Mini-Radio Bar**, top-right **Clock & Weather** glass pill, Open-Meteo 5-day forecasts, optional idle **Ambient Screensaver**, and a full **Settings & Reminders Manager**.

## Installing the Unsigned `.ipa` on Apple TV

GitHub Actions builds **`GlzTV-tvOS-v<version>-unsigned.ipa`** automatically on every Apple TV commit and unified `v*` release tag:

1. Download **`GlzTV-tvOS-v<version>-unsigned.ipa`** from [GitHub Releases](https://github.com/yadielglz/glz-tv/releases) (or **Actions → Apple TV build (tvOS)**).
2. **With Sideloadly** (Mac or Windows):
   - Pair your Apple TV wirelessly on the same Wi-Fi network.
   - Drag `GlzTV-tvOS-v<version>-unsigned.ipa` into Sideloadly, sign in with your Apple ID, and click **Start**.
   - Free Apple IDs require re-signing every 7 days; paid Apple Developer accounts (\$99/yr) stay signed for 1 year.
3. **With Xcode on a Mac**:
   - Run `brew install xcodegen && cd appletv && xcodegen generate && open GlzTV.xcodeproj`.
   - Select your Apple TV, pick your Development Team under **Signing & Capabilities**, and press **Run (⌘R)**.
