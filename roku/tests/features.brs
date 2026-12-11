sub Main()
    m.failed = 0
    Assert(EventSeconds("1793131200123") = 1793131200, "event millisecond timestamps keep second precision")
    Assert(EventSeconds("") = 0, "missing event time is safe")
    Assert(RadioFormat("https://radio.example/live.m3u8?token=x") = "hls", "HLS radio format")
    Assert(RadioFormat("https://radio.example/live.aac") = "es.aac-adts", "AAC radio format")
    Assert(RadioFormat("https://liveaudio.lamusica.com/PR_WMEG_icy") = "es.aac-adts", "LaMusica ICY AAC+ radio format")
    Assert(RadioFormat("https://televicentro.streamguys1.com/wkaqfm-icy?key=abc") = "es.aac-adts", "StreamGuys ICY AAC+ radio format")
    Assert(RadioFormat("https://server20.servistreaming.com:9023/stream?type=.mp3&_=1") = "es.aac-adts", "ServiStreaming port 9023 AAC+ radio format")
    Assert(RadioFormat("https://radio.example/live.m4a") = "mp4", "M4A radio format")
    Assert(RadioFormat("https://radio.example/live") = "mp3", "MP3 radio default")
    Assert(RadioFormat("https://radio.example/stream?type=.mp3") = "mp3", "MP3 query hint radio format")
    Assert(RadioFormat("https://radio.example/stream?format=aac") = "es.aac-adts", "AAC query hint radio format")
    Assert(RadioFormat("https://radio.example/stream?format=hls") = "hls", "HLS query hint radio format")
    Assert(RadioFormat("https://radio.example/listen?mp=/stream") = "mp3", "Mountpoint query hint radio format")
    Assert(RadioFormat("https://radio.example/listen?mp=/stream.aac") = "es.aac-adts", "AAC mountpoint query hint radio format")
    fbMp3 = RadioFormatFallbacks("https://radio.example/live")
    Assert(fbMp3.Count() = 4 and fbMp3[0] = "mp3" and fbMp3[1] = "es.aac-adts" and fbMp3[2] = "aac" and fbMp3[3] = "hls", "RadioFormatFallbacks puts primary mp3 first with unique fallbacks")
    fbAac = RadioFormatFallbacks("https://radio.example/stream?format=aac")
    Assert(fbAac.Count() = 4 and fbAac[0] = "es.aac-adts" and fbAac[1] = "aac" and fbAac[2] = "mp3" and fbAac[3] = "hls", "RadioFormatFallbacks puts primary es.aac-adts first without duplicates")
    fbHls = RadioFormatFallbacks("https://radio.example/live.m3u8")
    Assert(fbHls.Count() = 4 and fbHls[0] = "hls" and fbHls[1] = "es.aac-adts" and fbHls[2] = "aac" and fbHls[3] = "mp3", "RadioFormatFallbacks puts primary hls first without duplicates")
    Assert(WeatherCondition(95) = "Thunderstorms", "weather conditions decode WMO codes")
    Assert(WeatherCondition(invalid) = "Conditions unavailable", "missing weather code does not crash UI")
    Assert(WeatherNumber(invalid, "°F") = "--°F", "missing temperatures stay unknown")
    Assert(WeatherNumber(80.6, "°F") = "81°F", "temperature rounding")
    forecast = {place: "San Juan, Puerto Rico", current: {temperature_2m: 81, apparent_temperature: 85, relative_humidity_2m: 70, wind_speed_10m: 5, weather_code: 3}, daily: {time: ["2026-10-27"], temperature_2m_max: [86], temperature_2m_min: [75], precipitation_probability_max: [60], weather_code: [61]}}
    lines = WeatherLines(forecast)
    Assert(Instr(1, lines, "San Juan, Puerto Rico") > 0, "weather displays resolved location")
    Assert(Instr(1, lines, "2026-10-27") > 0 and Instr(1, lines, "60%") > 0, "daily forecast and rain probability")
    Assert(Instr(1, lines, "Open-Meteo.com") > 0, "weather attribution")
    summary = {"now": {title: "Old", start: 100, end: 200}, "next": {title: "Current", start: 200, end: 300}}
    Assert(CurrentProgramme(summary, 250).title = "Current", "now/next advances locally before next server refresh")
    Assert(NextProgramme(summary, 250) = invalid, "promoted next programme is not duplicated as upcoming")
    Assert(NextProgramme(summary, 150).title = "Current", "future next programme is returned while now is active")
    Assert(CurrentProgramme(summary, 350) = invalid, "expired programme is not shown as current")
    Assert(CurrentProgramme(invalid, 250) = invalid, "missing guide is safe")
    summaries = {"cnn.us": summary}
    Assert(ChannelSummary(summaries, "CNN.US") <> invalid, "ChannelSummary resolves mixed-case tvg-id across SceneGraph boundary")
    Assert(ChannelSummary(summaries, "missing") = invalid, "ChannelSummary returns invalid when channel is absent")
    lineup = [{url: "https://a.example/1.m3u8"}, {url: "https://a.example/2.m3u8"}, {url: "https://a.example/3.m3u8"}]
    Assert(AdjacentChannelIndex(lineup, "https://a.example/1.m3u8", -1) = 2, "channel up wraps to end of lineup")
    Assert(AdjacentChannelIndex(lineup, "https://a.example/3.m3u8", 1) = 0, "channel down wraps to start of lineup")
    osd = OsdDetails({id: "CNN.US", number: "12", title: "CNN", group: "News", eventTitle: ""}, summaries, "", 150)
    Assert(osd.number = "CH 12" and osd.title = "CNN", "OSD formats channel number and title")
    Assert(Instr(1, osd.nowLine, "Old") > 0 and Instr(1, osd.nextLine, "Current") > 0, "OSD populates Now and Next programme lines")
    eventOsd = OsdDetails({id: "e1", number: "30-01", title: "SPORTS PPV", eventTitle: "Yankees vs Red Sox", league: "MLB", eventStart: 100, eventEnd: 300}, {}, "", 150)
    Assert(Instr(1, eventOsd.nowLine, "Yankees vs Red Sox") > 0 and Instr(1, eventOsd.nextLine, "MLB") > 0, "OSD formats PPV event details")
    movieOsd = OsdDetails({id: "movie:m1", number: "2024", title: "Dune", group: "2024 · 166 min · Sci-Fi", description: "Arrakis story", isMovie: true}, {}, "", 150)
    Assert(movieOsd.number = "2024" and Instr(1, movieOsd.nowLine, "166 min") > 0 and movieOsd.nextLine = "Arrakis story", "OSD formats Movie metadata and synopsis")
    welcome = GuestWelcomeSummary({guestName: "Marcos", guestExperience: {propertyName: "Condado Suite", welcomeMessage: "Enjoy your stay", roomNumber: "402", wifiName: "GLZ-WiFi", frontDesk: "Ext 0", checkoutTime: "8 AM - 10 PM"}}, forecast)
    Assert(Instr(1, welcome.headline, "Condado Suite") > 0 and Instr(1, welcome.headline, "Marcos") > 0, "Home welcome card includes legacy propertyName and viewer name")
    Assert(Instr(1, welcome.body, "Unit 402") > 0 and Instr(1, welcome.body, "Room 402") = 0 and Instr(1, welcome.body, "Support: Ext 0") > 0 and Instr(1, welcome.body, "Hours: 8 AM - 10 PM") > 0 and Instr(1, welcome.body, "GLZ-WiFi") > 0 and Instr(1, welcome.weatherPill, "81°F") > 0, "Home welcome card renders Unit/Support/Hours from legacy wire JSON keys")
    defaultGuest = GuestWelcomeSummary({guestName: "Guest", guestExperience: {propertyName: "GLZ Home"}}, forecast)
    Assert(defaultGuest.headline = "GLZ Home" and NormalizeViewerName("Guest") = "" and NormalizeViewerName("Viewer") = "", "Legacy Guest/Viewer default names are omitted from welcome headline")
    q = Chr(34)
    catalog = ParseCatalog("#EXTM3U" + Chr(10) + "#EXTINF:-1 tvg-id=" + q + "event.one" + q + " x-event-title=" + q + "Team A vs Team B" + q + " x-event-league=" + q + "MLB" + q + " x-event-start=" + q + "1793131200000" + q + " x-event-end=" + q + "1793141200000" + q + ",SPORTS PPV" + Chr(10) + "https://example/live.m3u8", {})
    Assert(catalog.channels[0].id = "event.one", "EPG uses playlist tvg-id")
    Assert(catalog.channels[0].eventTitle = "Team A vs Team B" and catalog.channels[0].league = "MLB", "PPV event metadata carries through parser")
    Assert(catalog.channels[0].eventStart = 1793131200, "PPV event start time")

    ' Favorites & Recent Channels persistence and lookup helpers
    Assert(ChannelKey({id: "CNN.US", url: "https://a.example/cnn.m3u8", title: "CNN"}) = "cnn.us", "ChannelKey normalizes tvg-id to lowercase")
    Assert(ChannelKey({id: "", url: "https://a.example/2.m3u8", title: "Ch 2"}) = "https://a.example/2.m3u8", "ChannelKey falls back to url when id is empty")
    Assert(ChannelKey(invalid) = "", "ChannelKey handles invalid safely")

    favs = []
    favs = ToggleFavoriteChannel(favs, "CNN.US")
    favs = ToggleFavoriteChannel(favs, "espn.us")
    Assert(favs.Count() = 2 and IsFavoriteChannel(favs, "cnn.us") and IsFavoriteChannel(favs, "ESPN.US"), "ToggleFavoriteChannel adds and IsFavoriteChannel matches case-insensitively")
    favs = ToggleFavoriteChannel(favs, "cnn.us")
    Assert(favs.Count() = 1 and not IsFavoriteChannel(favs, "CNN.US") and IsFavoriteChannel(favs, "espn.us"), "ToggleFavoriteChannel removes existing favorite on second toggle")
    favs = ToggleFavoriteChannel(favs, "   ")
    Assert(favs.Count() = 1, "ToggleFavoriteChannel ignores blank keys")

    serialized = SerializeIdList(["CNN.US", "espn.us", "cnn.us", ""])
    reparsed = ParseIdList(serialized)
    Assert(reparsed.Count() = 2 and reparsed[0] = "cnn.us" and reparsed[1] = "espn.us", "SerializeIdList and ParseIdList round-trip JSON arrays with deduplication")
    csvParsed = ParseIdList("Ch1, ch2 , CH1, ")
    Assert(csvParsed.Count() = 2 and csvParsed[0] = "ch1" and csvParsed[1] = "ch2", "ParseIdList also supports comma-separated lists")
    Assert(ParseIdList("").Count() = 0 and ParseIdList(invalid).Count() = 0, "ParseIdList handles empty and invalid inputs safely")

    recents = []
    for i = 1 to 12
        recents = RecordRecentChannel(recents, "ch." + i.ToStr(), 10)
    end for
    Assert(recents.Count() = 10 and recents[0] = "ch.12" and recents[9] = "ch.3", "RecordRecentChannel caps at max 10 items with most recent first")
    recents = RecordRecentChannel(recents, "CH.5", 10)
    Assert(recents.Count() = 10 and recents[0] = "ch.5" and recents[1] = "ch.12", "RecordRecentChannel deduplicates existing channel by moving it to front")
    recents = RecordRecentChannel(recents, "", 10)
    Assert(recents.Count() = 10 and recents[0] = "ch.5", "RecordRecentChannel ignores blank keys")

    sampleChannels = [
        {id: "ch.1", url: "https://a.example/1.m3u8", title: "Channel 1"}
        {id: "ch.2", url: "https://a.example/2.m3u8", title: "Channel 2"}
        {id: "ch.3", url: "https://a.example/3.m3u8", title: "Channel 3"}
        {id: "movie:m1", url: "https://a.example/m1.mp4", title: "Movie 1", isMovie: true}
    ]
    resolved = ResolveChannelsByKeys(sampleChannels, ["ch.3", "missing", "CH.1", "movie:m1", "ch.2"], 2)
    Assert(resolved.Count() = 2 and resolved[0].id = "ch.3" and resolved[1].id = "ch.1", "ResolveChannelsByKeys preserves key order, skips missing/movies, and honors max cap")

    ' First-Run Welcome Flow helpers
    Assert(ShouldShowFirstRun("", "") = true, "ShouldShowFirstRun launches when first_run_done is empty and unpaired")
    Assert(ShouldShowFirstRun(invalid, invalid) = true, "ShouldShowFirstRun handles invalid values safely")
    Assert(ShouldShowFirstRun("1", "") = false, "ShouldShowFirstRun skips when first_run_done is 1")
    Assert(ShouldShowFirstRun("", "tok-abc123") = false, "ShouldShowFirstRun skips existing paired devices")
    Assert(ShouldShowFirstRun("1", "tok-abc123") = false, "ShouldShowFirstRun skips when both done and paired")

    pairLoading = FirstRunPairingStatus("", "", false, "")
    Assert(pairLoading.codeText = "Loading…" and Instr(1, pairLoading.statusText, "Requesting") > 0, "FirstRunPairingStatus shows loading before code arrives")
    pairWaiting = FirstRunPairingStatus("GLZ-8421", "", false, "")
    Assert(pairWaiting.codeText = "GLZ-8421" and pairWaiting.statusText = "Waiting for approval on GLZ Hub…", "FirstRunPairingStatus shows live code and auto-polling status")
    pairErr = FirstRunPairingStatus("GLZ-8421", "Network timeout", false, "")
    Assert(pairErr.codeText = "GLZ-8421" and pairErr.statusText = "Network timeout", "FirstRunPairingStatus surfaces error while preserving code")
    pairDone = FirstRunPairingStatus("", "", true, "Living Room Roku")
    Assert(pairDone.codeText = "PAIRED" and Instr(1, pairDone.statusText, "Living Room Roku") > 0, "FirstRunPairingStatus handles already-paired device")

    readySummary = FirstRunReadySummary("Living Room Roku", 42, 8, true)
    Assert(readySummary.deviceLine = "Connected to GLZ Hub · Living Room Roku", "FirstRunReadySummary shows paired device name")
    Assert(Instr(1, readySummary.countsLine, "42 Live Channels") > 0 and Instr(1, readySummary.countsLine, "8 Radio Stations") > 0, "FirstRunReadySummary shows loaded channel and radio counts")
    readySingular = FirstRunReadySummary("", 1, 1, true)
    Assert(readySingular.deviceLine = "Connected to GLZ Hub · Roku TV" and Instr(1, readySingular.countsLine, "1 Live Channel") > 0 and Instr(1, readySingular.countsLine, "1 Radio Station") > 0, "FirstRunReadySummary handles singular counts and default device name")
    readyUnpaired = FirstRunReadySummary("", 0, 0, false)
    Assert(Instr(1, readyUnpaired.deviceLine, "Not yet paired") > 0, "FirstRunReadySummary handles unpaired state")

    ' ProgrammeProgress helper for DirecTV HD progress bars
    Assert(ProgrammeProgress(invalid, 1500) = 0.0, "ProgrammeProgress returns 0 for invalid programme")
    Assert(ProgrammeProgress({ start: 1000, end: 1000 }, 1000) = 0.0, "ProgrammeProgress guards zero duration")
    Assert(ProgrammeProgress({ start: 1000, end: 2000 }, 900) = 0.0, "ProgrammeProgress clamps before start to 0")
    Assert(ProgrammeProgress({ start: 1000, end: 2000 }, 1500) = 0.5, "ProgrammeProgress computes midpoint accurately")
    Assert(ProgrammeProgress({ start: 1000, end: 2000 }, 2500) = 1.0, "ProgrammeProgress clamps after end to 1")

    ' v1.48.7.15 OSD button order, Sleep timer, Channel Surfer dwell & cyclical wrap, and Entertainment Apps
    osdOrder = OsdButtonOrder()
    Assert(osdOrder.Count() = 8 and osdOrder[0] = "Guide" and osdOrder[1] = "Info" and osdOrder[2] = "CC" and osdOrder[3] = "Audio" and osdOrder[4] = "Apps" and osdOrder[5] = "Multi-View" and osdOrder[6] = "Favorite" and osdOrder[7] = "Sleep", "OsdButtonOrder matches exact v1.48.7.15 strip order without Channels")
    Assert(ChannelSurfDwellSeconds() = 9.0, "ChannelSurfDwellSeconds is 9.0s")
    Assert(WrapChannelIndex(0, -1, 5) = 4, "WrapChannelIndex wraps upward from first to last")
    Assert(WrapChannelIndex(4, 1, 5) = 0, "WrapChannelIndex wraps downward from last to first")
    Assert(WrapChannelIndex(2, 1, 5) = 3 and WrapChannelIndex(0, 1, 0) = -1, "WrapChannelIndex steps normally and guards empty lineup")
    Assert(NextSleepTimerMinutes(0) = 15 and NextSleepTimerMinutes(15) = 30 and NextSleepTimerMinutes(30) = 60 and NextSleepTimerMinutes(60) = 90 and NextSleepTimerMinutes(90) = 0, "NextSleepTimerMinutes cycles Off->15m->30m->60m->90m->Off")
    Assert(SleepTimerLabel(0) = "Sleep" and SleepTimerLabel(30) = "Sleep 30m", "SleepTimerLabel formats Off and active durations")
    defaultApps = ResolveEntertainmentApps({})
    Assert(defaultApps.Count() = 10 and defaultApps[0].name = "Netflix" and defaultApps[0].accent = "0xE50914FF", "ResolveEntertainmentApps falls back to curated Roku apps with full-bleed brand fills")
    customApps = ResolveEntertainmentApps({ entertainmentApps: [{ name: "Glz Cinema", subtitle: "Featured", bannerUrl: "https://cdn.example/banner.jpg", accentColor: "#1990FF", rokuChannelId: "999" }] })
    Assert(customApps.Count() = 1 and customApps[0].name = "Glz Cinema" and customApps[0].artwork = "https://cdn.example/banner.jpg" and customApps[0].accent = "0x1990FFFF", "ResolveEntertainmentApps parses GlzHub apps with banner artwork and normalized hex fill")

    ' Live Sports Scoreboard parsing, sorting, smart live event validation, and channel matching
    espnJson = "{" + q + "events" + q + ":[{" + q + "id" + q + ":" + q + "401" + q + "," + q + "status" + q + ":{" + q + "type" + q + ":{" + q + "state" + q + ":" + q + "in" + q + "," + q + "shortDetail" + q + ":" + q + "2nd - 8:31" + q + "}}," + q + "competitions" + q + ":[{" + q + "broadcasts" + q + ":[{" + q + "names" + q + ":[" + q + "FOX" + q + "]}]," + q + "competitors" + q + ":[{" + q + "homeAway" + q + ":" + q + "away" + q + "," + q + "score" + q + ":" + q + "0" + q + "," + q + "curatedRank" + q + ":{" + q + "current" + q + ":99}," + q + "team" + q + ":{" + q + "abbreviation" + q + ":" + q + "MICH" + q + "," + q + "shortDisplayName" + q + ":" + q + "Michigan" + q + "," + q + "displayName" + q + ":" + q + "Michigan Wolverines" + q + "," + q + "logo" + q + ":" + q + "https://cdn/mich.png" + q + "}},{" + q + "homeAway" + q + ":" + q + "home" + q + "," + q + "score" + q + ":" + q + "14" + q + "," + q + "curatedRank" + q + ":{" + q + "current" + q + ":2}," + q + "team" + q + ":{" + q + "abbreviation" + q + ":" + q + "OSU" + q + "," + q + "shortDisplayName" + q + ":" + q + "Ohio State" + q + "," + q + "displayName" + q + ":" + q + "Ohio State Buckeyes" + q + "," + q + "logo" + q + ":" + q + "https://cdn/osu.png" + q + "}}]}]}]}"
    parsedGames = ParseEspnScoreboard(espnJson, "NCAA", "NCAAF")
    Assert(parsedGames.Count() = 1 and parsedGames[0].awayName = "Michigan" and parsedGames[0].homeRank = 2 and parsedGames[0].primaryBroadcast = "FOX", "ParseEspnScoreboard extracts teams, scores, rankings, and broadcasts")
    Assert(Instr(1, parsedGames[0].headline, "Michigan 0") > 0 and Instr(1, parsedGames[0].headline, "#2 Ohio State 14") > 0, "ScoreboardRowHeadline formats ranked live scoreline")

    unsortedGames = [{ id: "1", state: "post", primaryBroadcast: "FOX", awayRank: 0, homeRank: 0 }, { id: "2", state: "pre", primaryBroadcast: "ESPN", awayRank: 0, homeRank: 0 }, { id: "3", state: "in", primaryBroadcast: "FOX", awayRank: 0, homeRank: 2 }]
    sortedGames = SortSportsGames(unsortedGames)
    Assert(sortedGames[0].id = "3" and sortedGames[1].id = "2" and sortedGames[2].id = "1", "SortSportsGames prioritizes LIVE over UPCOMING over FINAL")

    Assert(IsValidLiveEventChannel({ url: "https://s/1.m3u8", title: "NBA 13", group: "Live Events", eventTitle: "NBA 13", eventEnd: 0 }, 1000) = false, "IsValidLiveEventChannel rejects numbered placeholder channels")
    Assert(IsValidLiveEventChannel({ url: "https://s/2.m3u8", title: "SPORTS PPV", group: "Live Events", eventTitle: "No Event Scheduled 2098-12-31", eventEnd: 0 }, 1000) = false, "IsValidLiveEventChannel rejects No Event / 2098 placeholders")
    Assert(IsValidLiveEventChannel({ url: "https://s/3.m3u8", title: "PPV 1", group: "Live Events", eventTitle: "Lakers vs Celtics", eventEnd: 100 }, 5000) = false, "IsValidLiveEventChannel rejects expired events")
    Assert(IsValidLiveEventChannel({ url: "https://s/4.m3u8", title: "PPV 1", group: "Live Events", eventTitle: "Lakers vs Celtics", eventEnd: 9000 }, 5000) = true, "IsValidLiveEventChannel keeps active verified live events")

    sportsLineup = [
        { id: "foxnews.us", number: "36", title: "FOX News Channel", callSign: "FNC", group: "News", url: "https://s/fnc.m3u8", eventTitle: "" }
        { id: "wofl.us", number: "4", title: "FOX Orlando", callSign: "WOFL", group: "Locals", url: "https://s/fox.m3u8", eventTitle: "" }
        { id: "espn2.us", number: "12", title: "ESPN 2", callSign: "ESPN2", group: "Sports", url: "https://s/espn2.m3u8", eventTitle: "" }
    ]
    sportsSummaries = { "wofl.us": { "now": { title: "Live: College Football", start: 100, end: 5000 } } }
    matchedCh = MatchScoreboardChannel(parsedGames[0], sportsLineup, sportsSummaries, 500)
    Assert(matchedCh <> invalid and matchedCh.id = "wofl.us", "MatchScoreboardChannel maps FOX broadcast to FOX Orlando without matching FOX News")
    enrichedLine = ResolveChannelShowLine(sportsLineup[1], sportsSummaries, parsedGames, 500)
    Assert(Instr(1, enrichedLine, "Michigan 0") > 0 and Instr(1, enrichedLine, "#2 Ohio State 14") > 0, "ResolveChannelShowLine enriches generic College Football EPG with live matchup & score")

    ' v1.48.7.30 Top Navigation Tab Order, Sports Filter Chips, Clean Scoreboard Formatting & Stale Game Filtering
    navTabs = TopNavTabs()
    Assert(navTabs.Count() = 8 and navTabs[0] = "Home" and navTabs[1] = "Guide" and navTabs[2] = "Sports" and navTabs[3] = "Apps" and navTabs[4] = "Movies" and navTabs[5] = "Radio" and navTabs[6] = "Weather" and navTabs[7] = "Settings", "TopNavTabs matches exact order: Home, Guide, Sports, Apps, Movies, Radio, Weather, Settings")
    navViews = TopNavViews()
    Assert(navViews.Count() = 8 and navViews[0] = "home" and navViews[1] = "guide" and navViews[2] = "sports" and navViews[3] = "apps" and navViews[4] = "movies" and navViews[5] = "radio" and navViews[6] = "weather" and navViews[7] = "settings", "TopNavViews replaces live with sports in exact order")

    chips = SportsFilterChips()
    Assert(chips.Count() = 7 and chips[0] = "ALL" and chips[1] = "LIVE" and chips[2] = "NBA" and chips[3] = "NFL" and chips[4] = "MLB" and chips[5] = "NHL" and chips[6] = "NCAA", "SportsFilterChips includes ALL, LIVE, NBA, NFL, MLB, NHL, NCAA")

    liveNba = { league: "NBA", subLeague: "NBA", state: "in", awayAbbr: "LAL", homeAbbr: "BOS", awayScore: "98", homeScore: "94", displayClock: "4:12", period: 4, statusDetail: "4:12 - 4th", startTime: 0, primaryBroadcast: "ESPN" }
    Assert(FormatScoreboardLine(liveNba) = "LAL 98 - 94 BOS  4:12 Q4", "FormatScoreboardLine formats live NBA game as TEAM XX - XX TEAM  MM:SS Period")

    preNba = { league: "NBA", subLeague: "NBA", state: "pre", awayAbbr: "LAL", homeAbbr: "BOS", awayScore: "0", homeScore: "0", displayClock: "", period: 0, statusDetail: "11/28 - 7:30 PM EST", startTime: 0, primaryBroadcast: "ESPN" }
    Assert(FormatScoreboardLine(preNba) = "LAL @ BOS  7:30 PM", "FormatScoreboardLine formats upcoming game cleanly without date/tz clutter")

    postNba = { league: "NBA", subLeague: "NBA", state: "post", awayAbbr: "LAL", homeAbbr: "BOS", awayScore: "112", homeScore: "105", displayClock: "0:00", period: 4, statusDetail: "Final", startTime: 0, primaryBroadcast: "TNT" }
    Assert(FormatScoreboardLine(postNba) = "LAL 112 - 105 BOS  FINAL", "FormatScoreboardLine formats final game cleanly as TEAM XX - XX TEAM  FINAL")

    liveNhl = { league: "NHL", subLeague: "NHL", state: "in", awayAbbr: "BOS", homeAbbr: "NYR", awayScore: "2", homeScore: "1", displayClock: "11:05", period: 2, statusDetail: "11:05 - 2nd", startTime: 0, primaryBroadcast: "NHL Network" }
    Assert(FormatScoreboardLine(liveNhl) = "BOS 2 - 1 NYR  11:05 P2", "FormatScoreboardLine formats NHL period as P1/P2/P3")

    Assert(FormatScoreboardChannelBadge(liveNba, { number: "206", title: "ESPN" }) = "▶ CH 206 · ESPN", "FormatScoreboardChannelBadge formats matched direct-to-channel badge")
    Assert(FormatScoreboardChannelBadge(liveNba, invalid) = "ESPN · Open Guide", "FormatScoreboardChannelBadge formats unmatched broadcast fallback")

    Assert(ParseIsoSeconds("1970-01-01T00:00:00Z") = 0, "ParseIsoSeconds decodes Unix epoch exactly")
    nowSec = ParseIsoSeconds("2026-11-28T23:00:00Z")
    Assert(nowSec > 1790000000, "ParseIsoSeconds decodes 2026 ISO timestamp")
    staleFinal = { id: "old1", league: "NFL", subLeague: "NFL", state: "post", startTime: ParseIsoSeconds("2026-11-20T18:00:00Z") }
    recentFinal = { id: "new1", league: "NBA", subLeague: "NBA", state: "post", startTime: ParseIsoSeconds("2026-11-28T19:00:00Z") }
    upcomingToday = { id: "pre1", league: "NHL", subLeague: "NHL", state: "pre", startTime: ParseIsoSeconds("2026-11-29T01:00:00Z") }
    staleUpcoming = { id: "oldpre", league: "MLB", subLeague: "MLB", state: "pre", startTime: ParseIsoSeconds("2026-11-22T18:00:00Z") }
    freshList = FilterFreshSportsGames([staleFinal, recentFinal, upcomingToday, staleUpcoming], nowSec)
    Assert(freshList.Count() = 2 and freshList[0].id = "new1" and freshList[1].id = "pre1", "FilterFreshSportsGames drops stale games from prior days/weeks")

    chipGames = [
        { id: "g1", league: "NBA", subLeague: "NBA", state: "in" }
        { id: "g2", league: "NHL", subLeague: "NHL", state: "pre" }
        { id: "g3", league: "NCAA", subLeague: "NCAAF", state: "in" }
    ]
    Assert(FilterSportsGamesByChip(chipGames, "ALL").Count() = 3, "FilterSportsGamesByChip ALL returns all games")
    Assert(FilterSportsGamesByChip(chipGames, "LIVE").Count() = 2, "FilterSportsGamesByChip LIVE returns only in-progress games")
    Assert(FilterSportsGamesByChip(chipGames, "NHL").Count() = 1 and FilterSportsGamesByChip(chipGames, "NHL")[0].id = "g2", "FilterSportsGamesByChip NHL filters by league")
    Assert(FilterSportsGamesByChip(chipGames, "NCAA").Count() = 1 and FilterSportsGamesByChip(chipGames, "NCAA")[0].id = "g3", "FilterSportsGamesByChip NCAA matches college sub-leagues")

    ' v1.50.5.11 Cloud Favorites, Continue Watching / VOD Resume & Show Reminders
    mergedFavs = MergeFavoriteLists(["CNN.US", "espn.us"], ["espn.us", "HBO.US", " "])
    Assert(mergedFavs.Count() = 3 and mergedFavs[0] = "cnn.us" and mergedFavs[1] = "espn.us" and mergedFavs[2] = "hbo.us", "MergeFavoriteLists deduplicates and normalizes local + cloud favorites")
    favPayload = BuildFavoritesSyncPayload(["CNN.US", "espn.us"], "replace")
    Assert(Instr(1, favPayload, q + "favoritesMode" + q + ":" + q + "replace" + q) > 0 and Instr(1, favPayload, q + "favorites" + q) > 0, "BuildFavoritesSyncPayload preserves exact camelCase JSON keys")

    sampleMovie = { id: "movie:dune-2024", title: "Dune", logo: "https://cdn.example/dune.jpg", isMovie: true }
    Assert(MovieIdFromChannel(sampleMovie) = "dune-2024", "MovieIdFromChannel strips movie: prefix")
    Assert(FormatResumeTime(1450) = "24:10" and FormatResumeTime(65) = "01:05" and FormatResumeTime(3665) = "1:01:05", "FormatResumeTime formats MM:SS and H:MM:SS cleanly")
    Assert(IsVodCompleted(94, 100) = true and IsVodCompleted(93, 100) = false and IsVodCompleted(50, 0) = false, "IsVodCompleted enforces 94% completion threshold")

    vodMap = {}
    shortSave = UpdateLocalVodProgress(vodMap, sampleMovie, 9, 5400, 1733000000000.0#)
    Assert(shortSave.changed = false and shortSave.payloadJson = "", "UpdateLocalVodProgress ignores playback under 10s")

    midSave = UpdateLocalVodProgress(vodMap, sampleMovie, 1450, 5400, 1733000010000.0#)
    Assert(midSave.changed = true and midSave.completed = false and VodResumePosition(midSave.map, sampleMovie) = 1450, "UpdateLocalVodProgress saves resumable progress >= 10s")
    Assert(MovieResumePrefix(midSave.map, sampleMovie) = "Resume 24:10 · ", "MovieResumePrefix formats movie resume hint")
    Assert(Instr(1, midSave.payloadJson, q + "vodProgress" + q) > 0 and Instr(1, midSave.payloadJson, q + "positionSec" + q + ":1450") > 0, "UpdateLocalVodProgress emits exact camelCase vodProgress payload")

    doneSave = UpdateLocalVodProgress(midSave.map, sampleMovie, 5200, 5400, 1733000020000.0#)
    Assert(doneSave.changed = true and doneSave.completed = true and VodResumePosition(doneSave.map, sampleMovie) = 0, "UpdateLocalVodProgress removes local resume entry at >= 94%")
    Assert(Instr(1, doneSave.payloadJson, q + "completed" + q + ":true") > 0, "UpdateLocalVodProgress sends completed:true at >= 94%")

    ' Merge VOD progress by updatedAt and bound to latest 40 movies
    cloudVod = {
        "dune-2024": { "positionSec": 2000, "durationSec": 5400, "updatedAt": 1733000090000.0# }
        "older-film": { "positionSec": 600, "durationSec": 3600, "updatedAt": 1733000005000.0# }
    }
    mergedVod = MergeVodProgress(midSave.map, cloudVod, 40)
    Assert(VodResumePosition(mergedVod, sampleMovie) = 2000, "MergeVodProgress picks newer cloud entry by updatedAt")
    Assert(VodResumePosition(mergedVod, { id: "movie:older-film", title: "Old" }) = 600, "MergeVodProgress retains cloud-only entries")

    manyVod = {}
    for i = 1 to 45
        manyVod["m" + i.ToStr()] = { "positionSec": 300, "durationSec": 3600, "updatedAt": 1733000000000.0# + i * 1000.0# }
    end for
    bounded = ParseVodProgress(SerializeVodProgress(manyVod, 40))
    Assert(bounded.Count() = 40 and bounded.DoesExist("m45") and not bounded.DoesExist("m1"), "VOD progress persistence bounds registry JSON to latest 40 movies")

    ' Show Reminders window & firing dedupe
    baseMs = 1733000000000.0#
    rems = SanitizeReminders([
        { "id": "rem-now", "channelKey": "espn.us", "channelTitle": "ESPN", "programTitle": "NBA Tip-Off", "startMs": baseMs, "stopMs": baseMs + 3600000.0# }
        { "id": "rem-future", "channelKey": "cnn.us", "channelTitle": "CNN", "programTitle": "Later News", "startMs": baseMs + 600000.0#, "stopMs": baseMs + 4200000.0# }
    ])
    Assert(rems.Count() = 2, "SanitizeReminders normalizes synced reminders")
    fired = {}
    Assert(FindDueReminders(rems, fired, baseMs - 60001.0#).Count() = 0, "FindDueReminders does not fire before startMs - 60s")
    dueList = FindDueReminders(rems, fired, baseMs - 30000.0#)
    Assert(dueList.Count() = 1 and dueList[0].id = "rem-now", "FindDueReminders fires within [startMs - 60s, startMs + 120s]")
    Assert(FormatReminderToast(dueList[0]) = "Starting Now: NBA Tip-Off on ESPN", "FormatReminderToast formats clean Starting Now toast")
    fired["rem-now"] = true
    Assert(FindDueReminders(rems, fired, baseMs + 30000.0#).Count() = 0, "FindDueReminders does not re-fire already fired reminder")

    ' Continuous Live Playback layout & mode helpers
    layOff = ResolveVideoLayout("off", false)
    Assert(layOff.visible = false and layOff.width = 0 and layOff.showPipBadge = false, "ResolveVideoLayout off hides video")
    layFull = ResolveVideoLayout("fullscreen", false)
    Assert(layFull.visible = true and layFull.x = 0 and layFull.y = 0 and layFull.width = 1280 and layFull.height = 720 and layFull.scrimOpacity = 0.0 and layFull.showPipBadge = false, "ResolveVideoLayout fullscreen fills HD 1280x720 canvas with no scrim")
    layGuide = ResolveVideoLayout("guide_backdrop", false)
    Assert(layGuide.visible = true and layGuide.x = 0 and layGuide.y = 0 and layGuide.width = 1280 and layGuide.height = 720 and layGuide.scrimOpacity > 0.71 and layGuide.scrimOpacity < 0.73 and layGuide.showPipBadge = false, "ResolveVideoLayout guide_backdrop keeps video full-screen behind 0.72 scrim")
    layPipHd = ResolveVideoLayout("pip", false)
    Assert(layPipHd.visible = true and layPipHd.x = 960 and layPipHd.y = 500 and layPipHd.width = 284 and layPipHd.height = 160 and layPipHd.scrimOpacity = 0.0 and layPipHd.showPipBadge = true, "ResolveVideoLayout pip positions bottom-right mini-player cleanly in HD 1280x720 space")
    layPipFhd = ResolveVideoLayout("pip", false, 1920, 1080)
    Assert(layPipFhd.visible = true and layPipFhd.x = 1448 and layPipFhd.y = 768 and layPipFhd.width = 424 and layPipFhd.height = 238 and layPipFhd.showPipBadge = true, "ResolveVideoLayout pip matches exact FHD 1920x1080 coordinates when FHD dimensions are supplied")
    layMoviePip = ResolveVideoLayout("pip", true)
    layMovieGuide = ResolveVideoLayout("guide_backdrop", true)
    layMovieFull = ResolveVideoLayout("fullscreen", true)
    Assert(layMoviePip.visible = false and layMovieGuide.visible = false and layMovieFull.visible = true, "ResolveVideoLayout keeps movies fullscreen-only and disables backdrop/PiP for VOD")
    Assert(ResolveBrowsePlayerMode("guide", true) = "guide_backdrop" and ResolveBrowsePlayerMode("schedule", true) = "guide_backdrop", "ResolveBrowsePlayerMode uses guide_backdrop on Guide and Schedule")
    Assert(ResolveBrowsePlayerMode("home", true) = "pip" and ResolveBrowsePlayerMode("movies", true) = "pip" and ResolveBrowsePlayerMode("sports", true) = "pip", "ResolveBrowsePlayerMode uses pip on Home, Movies, and Sports")
    Assert(ResolveBrowsePlayerMode("guide", false) = "off", "ResolveBrowsePlayerMode returns off when no live channel is active")

    ' Movies & Series Metadata Parsing + Catalog Grouping
    s1 = ParseSeriesMetadata("Breaking Bad S01E02")
    Assert(s1.isSeries = true and s1.seriesTitle = "Breaking Bad" and s1.seasonNumber = 1 and s1.episodeNumber = 2, "ParseSeriesMetadata extracts S01E02 format")
    s2 = ParseSeriesMetadata("The Bear - S02E07 - Forks")
    Assert(s2.isSeries = true and s2.seriesTitle = "The Bear" and s2.seasonNumber = 2 and s2.episodeNumber = 7 and s2.episodeTitle = "Forks", "ParseSeriesMetadata extracts show, season, episode, and episode title")
    s3 = ParseSeriesMetadata("Stranger Things - Season 1 Episode 2")
    Assert(s3.isSeries = true and s3.seriesTitle = "Stranger Things" and s3.seasonNumber = 1 and s3.episodeNumber = 2, "ParseSeriesMetadata extracts Season X Episode Y format")
    s4 = ParseSeriesMetadata("The.Office.S03E10")
    Assert(s4.isSeries = true and s4.seriesTitle = "The Office" and s4.seasonNumber = 3 and s4.episodeNumber = 10, "ParseSeriesMetadata cleans dot-separated show names")
    sMovie = ParseSeriesMetadata("Dune: Part Two")
    Assert(sMovie.isSeries = false and sMovie.seriesTitle = "" and sMovie.seasonNumber = 0, "ParseSeriesMetadata leaves standalone movies as non-series")

    rawCatalogMovies = [
        { id: "m1", title: "Dune: Part Two", streamUrl: "https://cdn.example/dune.mp4", posterUrl: "https://cdn.example/dune.jpg", backdropUrl: "https://cdn.example/dune-bg.jpg", description: "Sci-fi epic", releaseYear: 2024, runtimeMinutes: 166, genres: ["Sci-Fi", "Action"] }
        { id: "ep2", title: "The Bear S01E02 - Hands", streamUrl: "https://cdn.example/bear102.mp4", posterUrl: "https://cdn.example/bear.jpg", backdropUrl: "https://cdn.example/bear-bg.jpg", description: "Kitchen drama", releaseYear: 2022, runtimeMinutes: 32, genres: ["Drama"] }
        { id: "ep1", title: "The Bear S01E01 - System", streamUrl: "https://cdn.example/bear101.mp4", posterUrl: "https://cdn.example/bear.jpg", releaseYear: 2022, runtimeMinutes: 30, genres: ["Drama"] }
        { id: "ep3", title: "The Bear - Season 2 Episode 1", streamUrl: "https://cdn.example/bear201.mp4", posterUrl: "https://cdn.example/bear.jpg", releaseYear: 2023, runtimeMinutes: 35, genres: ["Drama"] }
    ]
    parsedVod = ParseMovies(rawCatalogMovies, {})
    Assert(parsedVod.Count() = 4 and parsedVod[0].backdropUrl = "https://cdn.example/dune-bg.jpg" and parsedVod[0].releaseYear = 2024 and parsedVod[0].runtimeMinutes = 166 and parsedVod[0].genres.Count() = 2, "ParseMovies preserves backdropUrl, releaseYear, runtimeMinutes, and genres array")
    Assert(parsedVod[1].seriesTitle = "The Bear" and parsedVod[1].seasonNumber = 1 and parsedVod[1].episodeNumber = 2, "ParseMovies populates series metadata via ParseSeriesMetadata fallback")

    vodProgMap = {
        "ep2": { "positionSec": 754, "durationSec": 1920, "updatedAt": 1733000090000.0# }
        "m1": { "positionSec": 1200, "durationSec": 9960, "updatedAt": 1733000050000.0# }
    }
    grouped = GroupMoviesCatalog(parsedVod, vodProgMap)
    Assert(grouped.continueWatching.Count() = 2 and grouped.continueWatching[0].id = "movie:ep2" and grouped.continueWatching[1].id = "movie:m1", "GroupMoviesCatalog orders Continue Watching by most recent updatedAt")
    Assert(grouped.series.Count() = 1 and grouped.series[0].title = "The Bear" and grouped.series[0].countLabel = "2 Seasons · 3 Episodes", "GroupMoviesCatalog groups series episodes with X Seasons · Y Episodes badge")
    Assert(grouped.series[0].episodes[0].id = "movie:ep1" and grouped.series[0].episodes[1].id = "movie:ep2" and grouped.series[0].episodes[2].id = "movie:ep3", "GroupMoviesCatalog sorts series episodes ascending by season and episode")
    Assert(FormatEpisodeResumeHint(vodProgMap, grouped.series[0].episodes[1]) = "Resume 12:34 · S1E2", "FormatEpisodeResumeHint formats Resume MM:SS · S1E2")
    Assert(FormatEpisodeResumeHint(vodProgMap, grouped.series[0].episodes[0]) = "S1E1 · 30 min", "FormatEpisodeResumeHint formats unstarted episode code and runtime")
    hasCwSec = false : hasRecentSec = false : hasSeriesSec = false : hasSciFiSec = false : hasDramaSec = false
    for each sec in grouped.sections
        if sec.title = "Continue Watching" then hasCwSec = true
        if sec.title = "Recently Added" then hasRecentSec = true
        if sec.title = "TV Series" then hasSeriesSec = true
        if sec.title = "Sci-Fi" then hasSciFiSec = true
        if sec.title = "Drama" then hasDramaSec = true
    end for
    Assert(hasCwSec and hasRecentSec and hasSeriesSec and hasSciFiSec and hasDramaSec, "GroupMoviesCatalog produces Continue Watching, Recently Added, TV Series, and Genre sections")

    ' Color-Coded EPG category bucket, accent hex, and badge formatting
    Assert(EpgCategoryBucket("Basketball", "Entertainment") = "SPORTS", "EpgCategoryBucket classifies programme sports category ahead of channel group")
    Assert(EpgCategoryBucket("Feature Film", "General") = "MOVIES", "EpgCategoryBucket classifies movies category")
    Assert(EpgCategoryBucket("", "Cable News") = "NEWS", "EpgCategoryBucket falls back to channel group when category is empty")
    Assert(EpgCategoryBucket("Animated Family", "") = "KIDS", "EpgCategoryBucket classifies kids/family category")
    Assert(EpgCategoryBucket("Comedy Series", "") = "ENTERTAINMENT", "EpgCategoryBucket classifies entertainment category")
    Assert(EpgCategoryBucket("", "") = "GENERAL", "EpgCategoryBucket defaults to GENERAL")

    Assert(EpgCategoryAccentHex("SPORTS") = "#10B981", "EpgCategoryAccentHex Sports emerald")
    Assert(EpgCategoryAccentHex("MOVIES") = "#F59E0B", "EpgCategoryAccentHex Movies amber")
    Assert(EpgCategoryAccentHex("NEWS") = "#EF4444", "EpgCategoryAccentHex News red")
    Assert(EpgCategoryAccentHex("KIDS") = "#A855F7", "EpgCategoryAccentHex Kids violet")
    Assert(EpgCategoryAccentHex("ENTERTAINMENT") = "#38BDF8", "EpgCategoryAccentHex Entertainment sky blue")
    Assert(EpgCategoryAccentHex("GENERAL") = "#64748B" and EpgCategoryAccentHex("UNKNOWN") = "#64748B", "EpgCategoryAccentHex General/fallback slate")

    sportProg = { title: "NBA Finals", category: "Sports", isLive: true, isNew: true, quality: "4K", icon: "https://cdn.example/nba.jpg" }
    sportBadges = FormatEpgBadges(sportProg, { title: "ESPN 4K", group: "Sports" })
    Assert(sportBadges.bucket = "SPORTS" and sportBadges.accentHex = "#10B981", "FormatEpgBadges resolves bucket and accent color")
    Assert(sportBadges.badges.Count() = 4 and sportBadges.badges[0] = "LIVE" and sportBadges.badges[1] = "NEW" and sportBadges.badges[2] = "4K" and sportBadges.badges[3] = "SPORTS", "FormatEpgBadges emits LIVE, NEW, 4K, and category in order")
    Assert(sportBadges.text = "LIVE · NEW · 4K · SPORTS", "FormatEpgBadges formats crisp badge summary string")

    hdFallback = FormatEpgBadges({ title: "Evening News", category: "News", isNew: true }, { title: "CNN HD", group: "News" })
    Assert(hdFallback.quality = "HD" and hdFallback.accentHex = "#EF4444" and hdFallback.text = "NEW · HD · NEWS", "FormatEpgBadges infers HD quality from channel title when programme quality is omitted")

    if m.failed > 0 then print "FAILURES: "; m.failed else print "ALL FEATURE TESTS PASSED"
end sub
sub Assert(condition as Boolean, label as String)
    if condition then print "PASS: "; label else m.failed++ : print "FAIL: "; label
end sub
