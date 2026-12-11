# GLZ TV for Apple TV (tvOS 16+)

Native SwiftUI + AVKit Apple TV client for GLZ TV & GLZ Hub.

## Features
- **GLZ Hub Pairing**: Displays a `GLZ-XXXXXX` pairing code, polls automatically until claimed in `glzhub.glztech.com/pair` with your chosen TV playlist, and stores the device token in the tvOS Keychain.
- **Continuous Live Playback**: Backing out of Live TV never kills the stream—Guide floats translucently over live video, and all other tabs (Home, Sports, Movies, Radio, Weather, Settings) keep the live channel playing in a floating bottom-right corner Mini-Player (PiP).
- **Color-Coded EPG**: Category color accents (Sports, Movies, News, Kids, Entertainment), `LIVE` / `NEW` / `HD` / `4K` pills, show artwork, and 24-hour schedules with Show Reminders.
- **Movies & TV Series**: Featured Hero Spotlight, Genre rails, TV Series season/episode grouping, and cloud-synced VOD Resume.
- **Cloud Sync**: Cross-device Favorites, Continue Watching, and Show Reminders synced with Android TV, Roku, and Web TV (`tv.glztech.com`).
- **Live Sports, Radio & Weather**: Live ESPN scoreboards with direct channel jump, background Live Radio, and Open-Meteo 5-day forecasts.

## Installing the Unsigned `.ipa` on Apple TV

GitHub Actions automatically builds **`GlzTV-tvOS-v<version>-unsigned.ipa`** on every Apple TV update and tagged release:

1. Download **`GlzTV-tvOS-v<version>-unsigned.ipa`** from the **Actions → Apple TV build (tvOS)** artifact (or the GitHub Release assets on `v*` tags).
2. **With Sideloadly** (Mac or Windows):
   - Pair your Apple TV wirelessly with Sideloadly (same Wi-Fi network).
   - Drag `GlzTV-tvOS-v<version>-unsigned.ipa` into Sideloadly, enter your Apple ID, and click **Start**.
   - Free Apple IDs require re-signing every 7 days; paid Apple Developer accounts (\$99/yr) stay signed for 1 year.
3. **With Xcode on a Mac**:
   - Run `brew install xcodegen && cd appletv && xcodegen generate && open GlzTV.xcodeproj`.
   - Select your Apple TV as the run destination, pick your Development Team under **Signing & Capabilities**, and press **Run (⌘R)**.
