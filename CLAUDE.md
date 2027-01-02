# CLAUDE.md — Project Handoff & Engineering Notes

**Current Version:** `v2.01.01.06` (codename `caribe`)  
**Repo:** `yadielglz/glz-tv`

## 1. Repository Layout
- **`app/`** — Android TV / Google TV & Android Mobile app (Jetpack Compose, Kotlin).
- **`glzhub/`** — Cloudflare Worker backend (`src/index.ts`, `src/web-tv.ts`, `src/roku-guide.ts`), Admin Hub (`public/index.html`, `public/app.js`, `public/sw.js`), and Web TV (`public/tv/index.html`, `public/tv/tv.js`, `public/tv/tv.css`).
- **`roku/`** — Roku BrightScript channel (`manifest`).
- **`samsung/`** — Samsung TV app (Tizen 6.5+): a small shell that shows Web TV in a frame.
- **`appletv/`** — tvOS SwiftUI app (`project.yml`, `Sources/App/AppState.swift`).
- **`scripts/build-master-epg.mjs`** — Multi-source XMLTV merger that builds `glz-master-epg.xml.gz` (published via `.github/workflows/epg-refresh.yml`).
- **`BLUEBIRD.md`** — Design spec for the ticker (`bluebird`). Everything else uses the `caribe` look below.

## 2. Recent Changes

### The Hub, January 2027: channels without a guide, `gemelo`
- **Guide → a lineup** looks for channels without listings in all of its sources (`loadGuideTwins` in `app.js`, matching in `glzhub/public/guide-twins.js`). Only the same name under another ID is filled in by itself, with Undo. Anything else is asked, with what is on now. Never loosen that to "the closest": Canal 5 would get ESPN 5 and Ecuavisa the International schedule. Locals are never filled in by name.
- **Picks stay in the open lineup** unless the box for the others is on; it is off every time, and then only reaches lineups where that channel has no guide.
- **Saved with `guide`, not `metadata`** (`PATCH …/items/:id`, `guideMatchMetadata`), which skips the numbering rules so a match never moves a number. `guide_match` is what Undo needs, `guide_declined` what "None of these" turned down.
- **Ecuavisa from Ecuador** (`Canal.Ecuavisa.(Ecuador).ec`) is the only channel the master feed takes from the EC1 file (`onlyKept`).

### `v2.01.01.06` and the Hub, January 2027: lists that close, `gavetas`, and staying signed in
- **Captions are the viewer's** (Android, 2.01.01.06): every sync used to put the Hub's `captions_enabled` back, which turned off captions turned on at the TV. Now a TV takes it only when it changed in the Hub (`hubChanged`), and the heartbeat reports a change made at the TV (`captions`), which the Hub saves only if that TV has its latest config version.
- **The Hub keeps its login** (`glzhub/public/session.js`): it is renewed with its refresh token, before it runs out and once after a 401. That token works once, so renewals run one at a time, also across tabs (`navigator.locks`). Only a refused renewal signs out, never a bad connection. Every request with the login goes through `api` or `signedFetch`; never put `state.session.access_token` in a `fetch` yourself.
- **TVs by location, Numbers by lineup:** both use `drawer` in `app.js`; what is open is kept in `glzhub_drawers`. A closed location says how many are on, need help or have an old app (`locationGroups` in `device-health.js`). A search or a filter opens what it finds.
- **Numbers:** every lineup has its own draft in `numbers.of`, and one Save sends only the edited ones. `inLineup`/`workOn` set which lineup `numbers.plan` means. `paintLineup` updates in place so typing keeps the focus. "Copy to every lineup" replaces the old "Change every lineup" switch: it asks first and is the only way an edit reaches other lineups.

### `v2.01.01.04`: a new app takes an old TV's place, `relevo` (Hub, Android TV)
- **Until October 2026 (versions named by date, `26.825.09`, `2026.1016.12`) the Android app was `com.glztv.app`**; since 1.42.6.02 it is `glz.tv.app`. Android sees two apps: the new one installs beside the old one and starts unpaired. The migration provider came with that same change, so nothing can be read from older ones.
- **Pair a TV → "Replacing one I have"** (Hub): `enrollment/claim` with `replacesDeviceId` keeps the device's row and all its settings, and changes only its login and app details (`replaceDevice`). That signs the old app out. A TV that is on with a good app is asked about first (`confirmReplace`). The rule for "old" is in `device-health.js` and `index.ts` (`hasOldAppId`), keep in step.
- **Home offers to uninstall the old app** (`OldAppRemoval.kt`, `OldAppRemovalDialog.kt`): only when this app is paired and has its settings, never over a picture, and again a day after an answer. TVs only.
- **`REQUEST_DELETE_PACKAGES` was missing**, so Android 9 and newer ignored "Uninstall" in Apps.

### `v2.01.01.02`: new version numbers, VOD, module defaults
- **Version numbers are year.month.week.version** (`2.01.01.02`): year 2 is 2027, week is the week of the month (1st to 7th is 1, up to 5), and the version goes up by 2 (`.02`, `.04`). Always two digits for month, week and version. `parseReleaseDate` reads the date from it; year 1 keeps the old rule (year.week.day.version).
- **Defaults on TVs:** Apps is Stage, VOD is Index, Radio is Dial (`GlzModule.default`). Only for TVs where nobody picked one: a saved choice stays, Standard included.
- **Movies is called VOD** on every screen, the Hub too, in both languages. Only the label: ids, preference keys, routes and API fields are still `movies`. Kinds of shows and channel number blocks keep "Movies".
- **Three more accents** (Android TV, phones, Hub): Flor (plum and pink), Café (brown and amber), Arena (sand, the second light one). Ask `isLight`, never `GlzLook.Light`.
- **Two more themes** (Android TV), seven in all. **Malecón** (`malecon`, accent Café): Home, the guide and the watching panel are the same rows of the next three hours (`MaleconRow`, `MaleconTimes` in `MaleconGuide.kt`) with a menu of words along the bottom (`maleconPlaces` in `MainActivity`); no top bar. OK on a later show sets a reminder. **Paseo** (`paseo`, accent Flor): one street of large cards. Its guide shows one channel at a time (left and right, or a typed number); up are the groups, down is what comes later, holding OK makes it a favorite.
- **Their panels** (`StreetOsd.kt`) lie on the picture, so they always take `GlzLooks.darkPalette`. Their height is measured (`panelHeight` in `ImmersivePlayerScreen`) and captions stay above it. "More" swaps the buttons (`GlzLayout.swapsMore`, Coqui too).
- **Their countdowns** (`NewYearStreets.kt`): fifteen lamps that go on one a minute (`lampsLit`), and cards that walk by (`walkingNumbers`). The last 15 minutes and midnight take the whole screensaver (`NewYearPage`).
- **The holiday theme is gone** (Android, Web TV, Hub). The New Year's countdown is a different thing and stays.

### `v2.0.0.10`: Android's screensaver stays away (Android TV)
- `keepScreenAwake` in `MainActivity.kt` holds the screen while our screensaver is up or counting down (`ownScreensaverKeepsAwake`), while radio is on (`isOn`: buffering and reconnecting too) and while live TV plays, small on Home included. Not with our screensaver off, over an open Settings, after the sleep timer, or on phones. A TV's own energy saver can't be stopped by an app.

### `v1.53.9.10`: New Year's countdown, `medianoche` (Android TV)
- **Each theme counts down its own way** (`NewYearCountdownOverlay.kt`): Caribe a sun that comes up, Flamboyan blocks, Coqui one tall number, Ceiba a ring that closes, Tide water that rises. December 31 from 18:00: a tag in the player's corner (`NewYearTag`); from 23:45 the theme's countdown; at midnight `NewYearFireworks` for 14 seconds. The screensaver shows the same ones large in the clock's place. A new theme needs a branch in `NewYearCountdown` and in the tag's mark.
- Midnight is the site's (`GlzTimeZoneSync`), not the box's. Player options: a preview any day, and a switch to hide it. The tag moves a few pixels every minute (OLED).

### `v1.53.9.10`: numbers per lineup, cities as blocks, wallpaper upload (Hub)
- **Each lineup has its own numbers** (Numbers saves only the lineups that were edited, since January 2027): `hub_settings` key `channel_number_plan:<owner>:<playlist>`; without one it uses the shared `channel_number_plan:<owner>`. `loadNumberPlan` takes the lineup and picks; `PUT number-plan` with `playlistId` saves one, with `plan: null` removes it. A copy of a lineup takes its numbers along.
- **"Same group in every lineup" is off every time** the channel editor opens. Rule of the owner: an edit never reaches other lineups unless that is switched on there and then.
- **A city can have its own block** (`NumberBlock.city`, named by `localCity`: a market code, or what the group says, so "Local Boston" needs no code). By antenna number (first number rounded down to ten, plus the channel; what doesn't fit takes a free one) or, with `antenna: false`, one after another with `picks` first. Cities without a block stay in `locals`. Numbers shows only the cities the picked lineup has; a shared block of another city is hidden there (`isElsewhere`). With a block for each city, the master's locals are organized too (`hasSeveralCities` skips them). `channel-group` with `unlock` frees hand-set numbers.
- **Wallpaper** (Locations → Wallpaper, or a TV's panel): `POST /api/v1/admin/wallpaper` puts the file in `EPG_BUCKET` under `wallpapers/<uuid>.<ext>`; `/media/wallpapers/…` serves it in parts. The ending matters (apps tell a video by it) and so does a new name each time (TVs cache by link). Pictures become a JPG of at most 1920 wide in the browser. Uploads no location uses go after a day, on the next upload.

### `v1.53.8.30`: a paired device keeps its login (Android)
- **A pairing code replaces the login.** `beginEnrollment` swaps the device's token at once, so it refuses on a paired device; Settings → GLZ Hub on a TV used to ask for one every time it was pressed, which logged the TV out. To pair again, remove the device in the Hub first (it notices on its next sync).
- **`GlzHubManager.sync` ignores an answer to an old token.** One that was on its way when a pairing began used to delete the new code.
- **No login, no request:** the Hub's playlist throws `HubNotPairedException` before it is asked for, with a message that says to pair again. The background sync carries on with the guide and app updates.

### `v1.53.8.25`: a theme each for Movies, Radio and Apps (Android TV)
- **Settings → Advanced theme:** `GlzModuleTheme` (Standard, `stage`, `index`, `dial`) is chosen per `GlzModule` (`apps_theme`, `radio_theme`, `movies_theme`), apart from theme and accent; any of them works with any of those. Standard is the screens as they were (the defaults are others since 2.01.01.02). TVs only; the Hub doesn't set them.
- **Stage:** what has the focus fills the top, rows under it (heaviest, big pictures). **Index:** categories, list or grid, details side by side. **Dial:** a tuner in the middle; number keys open apps 1 to 9 and play radio presets 1 to 6 (favorites first).
- **Files:** `MovieThemes.kt`, `RadioThemes.kt`, `AppThemes.kt`, and `ModuleKit.kt` for what they share. The old screens hand over at their top, so callbacks, series episodes and the app menu are the same. Screens under the ticker are lower than `LocalTvViewport` says: measure (`BoxWithConstraints`).
- **OK and hold OK:** use `tvHoldable`. It looks at the key before `clickable`, which otherwise swallows it: that is why holding OK on an app did nothing until now. It acts only on a press that began on it.
- **Focus:** something that goes away while it has the focus has to hand it on first (`focusAfterRemoval`, Stop in `Transport`, `menuOpen` in `ThemedApps`).
- **Radio frequencies** come out of the station's name (`stationDial`, "FM 95.7 | FIDELITY"); without one it counts as online.

### `v1.53.8.20`: theme and accent from the Hub
- **Hub → TV → Look** (Android, `glzhub/public/device-look.js`): saved as `schedule_rules.look` `{theme, accent, at}`, sent as `look` in the config. The TV takes each choice once (`GlzLayouts.takeHubChoice`, by `at`), so whoever changes it at the TV afterwards keeps theirs. The heartbeat reports what the TV has (`app_health.theme`, `accent`, `lookAt`), and that is what the panel shows. A save sends `look` only when it was changed.
- A new theme or accent has to be added in `GlzLayout.kt`/`GlzLook.kt` and in `device-look.js`; a test compares them. Phones only get the accent.

### `v1.53.8.15`: five themes, colors apart (Android TV)
- **Theme and accent are two settings.** Theme (`GlzLayout`, `app_layout`, TVs only) is how Home, the guide and the watching panel are laid out: Caribe (default), `flamboyan`, `coqui`, `ceiba`, `tide`. Accent (`GlzLook`, `app_look`, also on phones) is the colors; ids of the old looks are unchanged, only their labels (Caribe is "Teal"). A new theme brings its own accent unless the viewer picked another (`accentAfter`). Any theme works with any accent, Light included.
- **Flamboyan:** Home in three columns, now, next and tonight (`comingUp`, `tonightStart`); OK on a later show sets a reminder. **Coqui:** icon rail, big numbers, a guide that opens as a list of on now and next ("Full schedule" for the grid), player panel down the left side (`CoquiOsd`). **Ceiba:** menu with names, channels with logo and picture. **Tide:** the channel goes on full screen behind Home and beside the guide (`isLiveBackdrop`), the only theme that keeps full-size video under a menu: heaviest for weak boxes.
- **Files:** `ThemeKit.kt` has what they share (`showKind` colors, `FocusWhenOpen`, `LivePlayingChips`, `SideMenuHeader`), `SideMenu.kt` the menu of Coqui and Ceiba. Ask `hasSideMenu`/`hasColorGuide`, not the theme, where that is the question. `FocusWhenOpen` waits while `LocalScreenCovered`, or changing the theme in Settings would lose the focus to the screen behind.
- **Over a picture** use `DtvOnVideo` or `LookProgress(onVideo = true)`: the Light accent is dark on light.
- **Not done:** phones and Web TV have only the accents they had; the preview channel and property video on Home show only in Caribe; two games side by side in the ticker.

### `v1.53.8.10`: repairs before 2.1
- **Live picture (Android TV):** drawn on a plain video surface under the app's window (`behindWindow` in `VideoPlayer`), not a texture: less work and power for weak boxes, and full TV resolution. Home, the mini player and full screen are still one player that only changes size. Texture views remain for the small previews and property videos.
- **No video behind the guide:** the live player shrinks to 16x9 dp under it and only its sound is noticed. Don't remove it from the screen there: that would restart the stream.
- **Updates:** "Update automatically" on a TV installs by itself after 20 idle minutes or on the screensaver (Android 12+, `mayInstallNow`). Android 11 and older always ask, so the update window opens once a day while nothing plays. `noteState` records where an update stands; the heartbeat sends it with the Android version (`devices.app_health`) and the Hub says why a TV is behind (`device-health.js`). Commands to a TV that is off wait for it. Apps before 1.48 get `install_app` with the file's link, because they don't know `check_update`.
- **Version numbers** were year.week.day.version until 2.0.0.10. The day may have two digits (`isNewEra`), but apps up to 1.53.7.10 only see one digit: until they are gone, no 1.53.10 to 1.53.14.
- **Problems (Hub → TVs):** `ProblemReports.kt` sends crashes and channels that fail on every link to `/api/v1/devices/problems` (table `device_problems`, one counted row per TV and problem; a channel that plays again removes its own). Links are cut out on both sides, since they hold the provider's password. The workflow's files keep `mapping-*` to read a crash with.
- **Backup links:** a channel's `backup_url` (channel editor) goes to Android TVs and phones as `channelFallbacks` by channel number, and Web TV reads it from the lineup. Roku and Apple TV don't use it yet.

### `v1.53.7.10`: the number plan (Hub → Channels → Numbers)
- **Blocks the owner sets:** name, first and last number, types, and channels that go first (`picks`, matched by `channelNameKey`). Saved per owner in `hub_settings` as `channel_number_plan:<owner>`; without one the fixed `NUMBERING_TIERS` apply, and `defaultNumberPlan()` gives the same numbers as those (tested).
- **Order:** hand-set numbers, locals (hundred + antenna channel, Puerto Rico from 50), channels no block takes (they keep their number), `picks`, then the rest by type. Blocks may overlap locals and each other: only free numbers are used, and a full block spills into the next one of its type. "Organize" gives out all numbers at once (`seatChannels`), so a block with room elsewhere never takes the last number another block needs; who still doesn't fit gets the next free number after its block, with a reason.
- **Groups:** a block can also take the lineups' own groups by name (`groups`, matched by `groupNameKey`); they come before the types. The type that numbering works out is saved in `numbering_category`, but only one a person chose (`numbering_category_set`) comes before the group, so moving a channel to another group moves its number on the next "Organize".
- **Every lineup:** `channel-group` puts the same channels (`channelKey` in `app.js` = `channelNameKey`) of all lineups in one group: "Use everywhere" on Numbers, or the switch in the channel editor. Locals are left out.
- **The master:** "Organize" includes protected (`curated`) lineups; it counts them with `asIfOpen` and turns the protection off only when it applies. Where two cities want the same antenna number (`hasSeveralCities`), every local keeps the number it has.
- Everything that numbers a channel gets the plan through `numberingPlaylist` (`number_plan`) or `loadNumberPlan`; a new call site must pass it. `bulk-numbering` accepts a draft `numberPlan` for previews only, never with `apply`.
- Saving moves nothing. A lineup changes only on "Organize". Lineups numbered by hand (`manual`) never do.

### `v1.53.7.10`: Samsung TVs (Web TV)
- **The app is a shell** (`samsung/main.js`): Tizen gives remote keys, leaving and the screensaver only to pages inside the package, so the shell does those and shows `tv.glztech.com/?app=samsung` in a 1280x720 frame the TV enlarges. A Web TV deploy updates it; reinstall only when `samsung/` changes. The two talk with `postMessage({ glztv: "exit" | "playing" | "idle" })`.
- **`samsungApp` in `tv.js`:** something always has the focus (`keepTvFocus`), OK is handled by us, a field opens the keyboard only on OK, and Back twice on Home leaves. Remote key codes are in `remoteKey`.
- **Chromium 85** (2022 TVs): no `:is()`, `inset`, `color-mix()`, `aspect-ratio`, `dvh` or `:focus-visible` in `tv.css` without a fallback; a test checks it. Tints are `rgba(var(--bar-rgb), 0.9)`: change the `-rgb` line with its color.
- **D-pad, every device:** left and right stay in their row, up and down finish the list they are in first, and the guide moves one channel at a time at the same hour.

### `v1.53.7.10`: one panel for a TV or a viewer (Hub)
- A TV and a web viewer open in the same kind of panel (`dialog.sheet`): at the right on computers, the whole screen on phones. No tabs: the everyday settings are on top, the rest in closed parts (`.sheet-more`) that show their current value (`data-summary`).
- `SHEETS`/`openSheet` in `app.js` do opening, closing (X, Escape, Android's back gesture, a click beside it) and the question about unsaved changes. A new setting is a `.field` row: name at the left, value at the right; on/off is `role="switch"`, several of a few are `.chip`.
- The toast is a popover so it shows over open windows.

### `v1.53.4.25`: the phone or TV choice takes effect at once
- **TV or phone, per device:** both files contain both layouts. The choice made in setup or in Hub → device → App updates → "This device is a" (`app_type` in `schedule_rules`, sent as `appType`) picks the layout, and `MainActivity` restarts itself in it at once (`DeviceFormFactor.startLayout`, `layoutChoiceListener`). TV hardware always gets the TV layout; `auto` follows the installed file. Ask `DeviceFormFactor.isMobileExperience`, never `BuildConfig.IS_MOBILE`, what to draw. Updates keep the file a device has. (Until 1.53.4.20 the choice only decided which file the next update brought.)

### `v1.53.4.25`: guide sources (Hub and feed)
- **CableRebel is the last source everywhere** (`MASTER_EPG_SOURCES`, `orderEpgSourceUrlsForWorker`, `rankUrl` in `app.js`): a third of its channels carry several schedules on top of each other (TBS) and others are hours off (WFTV by 5). epgshare01 had none of that.
- **Stacked schedules are refused** in all three guide builders (`cleanSchedule` in `build-master-epg.mjs`, `isStackedSchedule` in `roku-guide.ts` and `epg-report.js`; same rule, keep in step): the channel is taken from the next source instead. The master feed keeps a local station from epgshare only if CableRebel lists it, to stay small enough for the Worker.
- **Background rebuilds must stay under about 2 s of CPU** or Cloudflare stops them half-way (`exceededCpu`, and guides quietly stop updating). So the Worker skips sources the master feed already contains (`isInMasterEpg`) and does one playlist per run, every 5 minutes (`AUTO_EPG_CRON`). Publishing from the browser reads everything.

### `v1.53.4.20`: phone bars, one release for everything
- **System bars (phones):** the phone build uses `Theme.GlzTv.Phone` (picked in `app/build.gradle`). The TV theme's `windowFullscreen` reports a status bar of zero height, so padding did nothing. `PhoneBars` in `MainActivity.kt` draws edge to edge; every full-page phone screen or bottom panel needs `statusBarsPadding()`/`navigationBarsPadding()`.
- **One release:** `android-release.yml` builds TV, phone and Roku for one version (no `-mob` input any more) and starts the Apple TV build, which attaches its file when GitHub has a Mac free. The phone file is `GLZ-TV-Mobile-<version>.apk`; TVs up to 1.53.4.15 take the first `.apk` listed, so never give it a name that sorts before `GLZ-TV-<version>.apk`. `apkFor` in `GithubUpdateManager.kt` picks the file for the device.

### `v1.53.4.15`: OLED and Light in the Android app
- **Text on a panel** uses `DtvChrome.PrimaryText`, never `Color.White`; tracks and faint fills use `PrimaryText.copy(alpha)`. Errors, success and text on gold are `Danger`, `Success`, `OnGold`.
- **Always dark:** the ticker, splash, screensaver, movie player, mini player and anything written over a picture. Those use `DtvOnVideo` with white text; in Light it borrows Caribe. A `ScreenBg` scrim under white text is unreadable in Light.
- **Logos:** `GlzLogo` picks the wordmark with dark letters (`*_ink.png`) in Light; the ticker keeps the white one. Channel logos sit on a dark box (`LogoFill`) because most are made for dark backgrounds.
- `GlzLookTest` checks the contrast of every look. Phone status icons follow the look (`PhoneBars`).

### `v1.53.4.10`: GLZ Hub and the phone app rebuilt
- **GLZ Hub:** five sections and the caribe look. Changes in a form wait for the one Save bar; there are no per-card Save buttons. Settings → Look is per browser: Dark, OLED (true black) or Light; `THEMES` in `app.js`, colors at the top of `styles.css`.
- **Phone app (`-mob`, `ui/mobile/`):** Home, Guide, Movies, Radio; Search, Weather, film and series are pages over them. Settings (`MobileSettingsScreen.kt`) save as you tap; TVs keep `SettingsDialog`. Phones have the same looks as TVs: the `Classic` colors are gone.
- **One live player on phones:** `GlzMobileRoot` calls `videoPlayerSlot` once and only changes its modifier for mini, upright and full screen. A second call would restart the stream. `MobileLivePage` draws under the picture and `MobileLiveControls` over it.
- **Phone text** is `tr("English", "Español")` from `MobileKit.kt`. What a screen shows is worked out in `MobileData.kt` (unit-tested), with no UI in it.
- **Publish All EPGs** ends with a results box: each playlist that failed and why, channels without listings, sources that couldn't be read, TVs not told to refresh. A clean run shows only the toast. The wording lives in `glzhub/public/epg-report.js` (unit-tested).

### `v1.53.3.55`: Web TV gets the caribe look, `MainActivity` split up
- **Web TV look:** same palettes and layout as Android TV. Colors are variables at the top of `tv.css` (`:root` is Caribe, `:root[data-look="night"]` is Night); use them, never a literal dark blue. Settings → Theme is per browser (`glz_tv_look`, `applyAppLook` in `tv.js`). Red Hat Display is the default font. Buttons that are already cream need the white focus ring (see "These are cream already" in `tv.css`), or the D-pad focus is invisible.
- **`MainActivity.kt` split (no behavior change):** `player/VideoPlayer.kt`, `ui/screens/{ImmersivePlayerScreen,SettingsDialog,SportsBarKioskScreen,MoviePlaybackScreen}.kt`, `ui/components/LiveMiniPlayerOverlay.kt`, `PreferenceKeys.kt`, `AppSupport.kt`. Screens nothing could open were removed, "You" included: a saved or Hub-set start screen of "You" opens Apps (`startSection`).
- **D-pad fixes:** the player's side menus hand focus to the panel they open (`keepDpadInside()`, not `exit = Cancel`, which blocks that). Sports Bar and the movie player start with something focused.
- **Ticker:** no INFO section. Guest Wi-Fi and the property message are not on the ticker on Android TV or the web; Wi-Fi stays on Home and Profile (Android TV only).
- **Player panel:** the GlzTV logo, clock and date are always at its right end, with or without the ticker below.

### `v1.53.3.50` (`caribe`): new Android TV look
- **Looks:** `GlzLook.kt` holds the palettes. TVs and phones choose Caribe (teal, default), Night (near black), OLED (true black) or Light under Settings → Accent (`app_look`; more since 1.53.8.15); it repaints live. Take colors from `DtvChrome`/`GoogleTvTokens`, which read the current palette. Never store one in a top-level `val` (it freezes the theme) or hard-code a dark blue.
- **Focus:** a cream ring on cards, or a cream fill with dark text (`DtvChrome.OnAccent`) on buttons. White text on `ElectricBlue` is unreadable: that color is cream now.
- **Shared parts:** `LookKit.kt` (`LookChip`, `LookTag`, `LookProgress`, `ShowArt`, `focusRing`, `tvPressable`). Any panel drawn over another screen needs `keepDpadInside()`, or the D-pad walks onto the screen behind.
- **Text:** sentence case (`sentenceCase()` keeps acronyms), 13 sp or larger outside the ticker and mini player.
- **Home:** one big card for what's on (it holds the live picture when a channel is playing), four tiles, local info at the side. **Guide:** the focused show's picture fades in above a half-hour grid (`guideCells`). **Watching:** one flat panel; captions sit above it (`computedCaptionBottomPadding` in `MainActivity.kt` must follow its height).
- **Screensaver:** a drawn sea horizon that follows the hour and the weather (`horizonScene`), with the clock drifting to protect the panel. A property picture or video from the Hub still replaces it. Startup uses the same scene at night.
- **Guide artwork:** `fillMissingArt` in `build-master-epg.mjs` gives a show without a picture the one another channel has for the same title. Generic titles (news, movie, "NBA Basketball") are left alone.

### `v1.53.3.30`: Mini EPG on a half-hour grid (Android TV)
- Opens on the :00/:30 before now with four half-hour columns and their times above. `miniEpgCells` (`DtvMiniEpgBar.kt`, unit-tested) gives each column to the programme that fills most of it, and the first always to what's on now; labels keep the real times.
- Channel numbers have a minimum width, not a fixed one: the app fonts differ in width and a fixed 40 dp cut `1204` to `120`.

### Ticker (`v1.53.3.15` on; one item at a time from `v1.53.7.10`)
- **One item at a time:** each slides in, stands still beside the pinned ribbon, and the next pushes it out. Reading time follows its length (3 to 4.5 s); one that doesn't fit waits, scrolls to its end and waits again. Android: `stepHeld` in `TickerTape.kt` (unit-tested) + `TickerCrawl` in `DtvSportsTickerBar.kt`. Web: `stepHeld`/`stepHeldItem` in `tv.js`. Keep the timings in step; scrolling speed on the web is `--tk-speed` (px/s) in `tv.css`.
- **The ribbon says what an item is**, so the item doesn't repeat it. Only when `ALERT` takes the ribbon's second part does the city or airport move into the item (`TickerSlide.label` / `tickerItemLabel`). Phones (web) have no second part, so there the item carries it (`.tk-phone-only`).
- **Pinned ribbon:** section + sub-section (`NFL│LIVE`, `NEWS│LOCAL`, `FOUR CORNERS│(I-4)`; red for `BREAKING`/`ALERT`). The second part is laid out *underneath* the first (`overlap` in `TickerRibbon`, negative margin on `.tk-tag-sub`), so a height change can't open a gap. 
- **Section bumper:** when the section changes, its color wipes across the bar with the name (`NCAAF` → `COLLEGE FOOTBALL`), holds, and folds back into the ribbon (1.45 s). The ribbon and tape are set up while covered. `stepBumper` in `TickerTape.kt` and `tv.js`; keep the timings in step. Off with reduced motion.
- **Traffic's ribbon** goes to `city│road sign` (the bumper already said TRAFFIC). Phones (web) show only the sign.
- **Flights fallback:** adsb.lol allows 500 requests a day per IP and refuses the Worker's shared address (429, `adsb_overhead_failed` in the logs). When the Hub has no aircraft, `/api/v1/devices/ticker` returns `flightsFrom`; the Android TV asks adsb.lol itself and posts the list to `/api/v1/devices/flights`, which adds airline, logo and route and caches it five minutes for the other TVs and web viewers in that area. Browsers can't ask (no CORS).
- **Reduced motion (web):** items change without sliding.

### `v1.53.1.10`: slimmer top bar, simpler ticker
- **Top bar (Android TV):** Home, Guide, Sports, Movies, Apps (+ Sports Bar when enabled). Weather opens from the temperature, Radio from Apps or Home's Radio tile, and the viewer name is the first row in Settings. The `LIVE` tab stays on every screen because it is the D-pad way into the mini player. **Web TV:** Home, Guide, Sports, Movies, Radio (no Apps screen there); `LIVE` is hidden on Home only.
- **Ticker order:** every section once per loop, whole and with its own intro; nothing is slipped in between and there are no limits per section (the owner asked for it; a long loop is fine). A section with an alert opens the loop, then leagues with live games, news, weather, traffic (at all hours), flights, other leagues. `planTickerOrder` + `nextInLoop` in `tv.js`, `TickerPlan.kt` on Android; keep both in step.
- **Ticker layout:** one data line. One 5-day slide. The logo/clock block shows only where there is no top bar.
- **`BREAKING`:** only real alerts match (`isBreakingHeadline`), so words like "restaurant alert" don't.
- **Guest Wi-Fi:** shown on Android TVs only; `/api/v1/web/bootstrap` no longer returns it.

### `v1.52.2.20`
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
When bumping the version, update all of these together:
- `app/build.gradle` (`versionCode` integer + `versionName`)
- `roku/manifest` (`glz_version`, `minor_version`, `build_version`)
- `appletv/project.yml` (`MARKETING_VERSION`, `CURRENT_PROJECT_VERSION`) and `appletv/Sources/App/AppState.swift`
- `glzhub/public/index.html`, `glzhub/public/app.js`, `glzhub/public/sw.js` (`CACHE_NAME` + asset URLs), `glzhub/public/tv/index.html` (`?v=...`)
- `glzhub/tests/web-tv.test.mjs` (cache-busting assertion)
- `README.md` and the version at the top of this file
- `versionCode` = major×100000 + minor×1000 + patch×100 + build (same formula as `android-release.yml`)

## 4. Verification Commands
- **GLZ Hub & Web TV:** `cd glzhub && npm test && npm run check`
- **Android Unit Tests:** `./gradlew testDebugUnitTest`
- **Note:** After deploying `scripts/build-master-epg.mjs` changes, trigger or wait for `.github/workflows/epg-refresh.yml` so `glz-master-epg.xml.gz` regenerates with normalized `+0000` timestamps.
