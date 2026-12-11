function EventSeconds(value as String) as Integer
    if Len(value) <= 3 then return 0
    return Left(value, Len(value) - 3).ToInt()
end function

function ClockLabel(seconds as Integer) as String
    if seconds <= 0 then return ""
    date = CreateObject("roDateTime")
    date.FromSeconds(seconds)
    date.ToLocalTime()
    hour = date.GetHours()
    suffix = " AM"
    if hour >= 12 then suffix = " PM"
    hour = hour mod 12
    if hour = 0 then hour = 12
    minute = date.GetMinutes().ToStr()
    if Len(minute) = 1 then minute = "0" + minute
    return hour.ToStr() + ":" + minute + suffix
end function

function ProgrammeLine(programme as Dynamic) as String
    if type(programme) <> "roAssociativeArray" then return "No programme information"
    return ClockLabel(programme.start) + " · " + Text(programme.title)
end function

function CurrentProgramme(summary as Dynamic, now as Integer) as Dynamic
    if type(summary) <> "roAssociativeArray" then return invalid
    for each key in ["now", "next"]
        programme = summary[key]
        if type(programme) = "roAssociativeArray"
            if programme.start <= now and programme.end > now then return programme
        end if
    end for
    return invalid
end function

function NextProgramme(summary as Dynamic, now as Integer) as Dynamic
    if type(summary) <> "roAssociativeArray" then return invalid
    upcoming = summary["next"]
    if type(upcoming) = "roAssociativeArray"
        if upcoming.start > now then return upcoming
    end if
    return invalid
end function

function ProgrammeProgress(programme as Dynamic, now as Integer) as Float
    if type(programme) <> "roAssociativeArray" then return 0.0
    startTime = programme.start
    endTime = programme.end
    if (type(startTime) <> "Integer" and type(startTime) <> "roInt") or (type(endTime) <> "Integer" and type(endTime) <> "roInt") then return 0.0
    if endTime <= startTime then return 0.0
    if now <= startTime then return 0.0
    if now >= endTime then return 1.0
    return (now - startTime) * 1.0 / (endTime - startTime)
end function

function ChannelSummary(summaries as Dynamic, id as String) as Dynamic
    if type(summaries) <> "roAssociativeArray" or id = "" then return invalid
    if summaries.DoesExist(id) then return summaries[id]
    lower = LCase(id)
    if summaries.DoesExist(lower) then return summaries[lower]
    for each key in summaries
        if LCase(key) = lower then return summaries[key]
    end for
    return invalid
end function

function AdjacentChannelIndex(channels as Object, currentUrl as String, delta as Integer) as Integer
    if type(channels) <> "roArray" or channels.Count() = 0 then return -1
    current = 0
    for i = 0 to channels.Count() - 1
        if Text(channels[i].url) = currentUrl
            current = i : exit for
        end if
    end for
    target = (current + delta) mod channels.Count()
    if target < 0 then target += channels.Count()
    return target
end function

function OsdDetails(channel as Dynamic, summaries as Dynamic, guideError as String, now as Integer) as Object
    if type(channel) <> "roAssociativeArray"
        return { number: "", title: "Live TV", nowLine: "No programme information", nextLine: "" }
    end if
    title = Text(channel.title, "Live channel")
    if channel.isMovie = true
        badge = "MOVIE"
        if Text(channel.number) <> "" and Text(channel.number) <> "VOD" then badge = Text(channel.number)
        nowLine = Text(channel.group, "Movie · On Demand")
        nextLine = Text(channel.description, "Streaming on demand from GlzHub")
        return { number: badge, title: title, nowLine: nowLine, nextLine: nextLine }
    end if
    number = Text(channel.number)
    if number <> "" then number = "CH " + number
    if Text(channel.eventTitle) <> ""
        nowLine = "Live Event: " + Text(channel.eventTitle)
        nextLine = Text(channel.league, "SPORTS")
        window = ClockLabel(channel.eventStart)
        if window <> "" then nextLine += " · " + window + " – " + ClockLabel(channel.eventEnd)
        return { number: number, title: title, nowLine: nowLine, nextLine: nextLine }
    end if
    summary = ChannelSummary(summaries, Text(channel.id))
    current = CurrentProgramme(summary, now)
    upcoming = NextProgramme(summary, now)
    nowLine = "Now: " + ProgrammeLine(current)
    if current = invalid and guideError <> "" then nowLine = guideError
    nextLine = Text(channel.group)
    if upcoming <> invalid then nextLine = "Next: " + ProgrammeLine(upcoming)
    return { number: number, title: title, nowLine: nowLine, nextLine: nextLine }
end function

function NormalizeViewerName(raw as Dynamic) as String
    name = Text(raw).Trim()
    if name = "" then return ""
    lower = LCase(name)
    if lower = "guest" or lower = "viewer" then return ""
    return name
end function

function GuestWelcomeSummary(config as Dynamic, weather as Dynamic) as Object
    headline = "Welcome to Glz TV"
    body = "Select a destination on the left or choose a quick action to start watching."
    logo = ""
    heroImage = ""
    locationLabel = ""
    if type(config) = "roAssociativeArray"
        locationLabel = Text(config.weatherLocation).Trim()
        viewerName = NormalizeViewerName(config.guestName)
        ge = config.guestExperience
        if type(ge) = "roAssociativeArray"
            prop = Text(ge.propertyName).Trim()
            if prop <> "" then headline = prop
            if viewerName <> "" then headline += " · Welcome, " + viewerName
            welcome = Text(ge.welcomeMessage).Trim()
            if welcome <> "" then body = welcome
            details = []
            if Text(ge.roomNumber).Trim() <> "" then details.Push("Unit " + Text(ge.roomNumber).Trim())
            if Text(ge.wifiName).Trim() <> ""
                wifi = "Wi-Fi: " + Text(ge.wifiName).Trim()
                if Text(ge.wifiInstructions).Trim() <> "" then wifi += " (" + Text(ge.wifiInstructions).Trim() + ")"
                details.Push(wifi)
            end if
            if Text(ge.frontDesk).Trim() <> "" then details.Push("Support: " + Text(ge.frontDesk).Trim())
            if Text(ge.checkoutTime).Trim() <> "" then details.Push("Hours: " + Text(ge.checkoutTime).Trim())
            if details.Count() > 0 then body += Chr(10) + Chr(10) + details.Join("  •  ")
            if Text(ge.noticeTitle).Trim() <> "" or Text(ge.noticeBody).Trim() <> ""
                body += Chr(10) + Chr(10) + Text(ge.noticeTitle, "Notice") + ": " + Text(ge.noticeBody)
            end if
            logo = Text(ge.logoUrl).Trim()
            heroImage = Text(ge.heroImageUrl).Trim()
        else if viewerName <> ""
            headline += " · Welcome, " + viewerName
        end if
    end if
    if type(weather) = "roAssociativeArray" and Text(weather.place) <> ""
        city = Text(weather.place).Split(",")[0].Trim()
        if city <> "" then locationLabel = city
    end if
    if locationLabel = "" then locationLabel = "San Juan"
    weatherPill = ""
    if type(weather) = "roAssociativeArray" and type(weather.current) = "roAssociativeArray"
        weatherPill = WeatherNumber(weather.current.temperature_2m, "°F") + " · " + locationLabel
    end if
    return { headline: headline, body: body, logo: logo, heroImage: heroImage, weatherPill: weatherPill }
end function

function RadioFormat(url as String) as String
    lower = LCase(url.Trim())
    parts = lower.Split("?")
    path = parts[0]
    query = ""
    if parts.Count() > 1 then query = parts[1]
    if Instr(1, path, ".m3u8") > 0 then return "hls"
    if Right(path, 4) = ".aac" or Right(path, 5) = ".aacp" or Instr(1, path, "_icy") > 0 or Instr(1, path, "-icy") > 0 or Instr(1, path, "lamusica.com/") > 0 or Instr(1, path, "server20.servistreaming.com:9022") > 0 or Instr(1, path, "server20.servistreaming.com:9023") > 0 then return "es.aac-adts"
    if Right(path, 4) = ".m4a" or Right(path, 4) = ".mp4" then return "mp4"
    if Right(path, 4) = ".mp3" then return "mp3"
    if query <> ""
        if Instr(1, query, ".m3u8") > 0 or Instr(1, query, "format=hls") > 0 or Instr(1, query, "type=hls") > 0 then return "hls"
        if Instr(1, query, "format=aac") > 0 or Instr(1, query, "type=aac") > 0 or Instr(1, query, "type=.aac") > 0 or Instr(1, query, "codec=aac") > 0 or Instr(1, query, ".aac") > 0 then return "es.aac-adts"
        if Instr(1, query, "format=mp4") > 0 or Instr(1, query, "format=m4a") > 0 or Instr(1, query, ".m4a") > 0 then return "mp4"
        if Instr(1, query, "type=.mp3") > 0 or Instr(1, query, "type=mp3") > 0 or Instr(1, query, "format=mp3") > 0 or Instr(1, query, ".mp3") > 0 then return "mp3"
        if Instr(1, query, "mp=/stream") > 0 then return "mp3"
    end if
    return "mp3"
end function

function RadioFormatFallbacks(url as String) as Object
    primary = RadioFormat(url)
    candidates = [primary, "es.aac-adts", "aac", "mp3", "hls"]
    unique = []
    seen = {}
    for each fmt in candidates
        if fmt <> "" and not seen.DoesExist(fmt)
            seen[fmt] = true
            unique.Push(fmt)
        end if
    end for
    return unique
end function

function WeatherCondition(code as Dynamic) as String
    if code = invalid then return "Conditions unavailable"
    if code = 0 then return "Clear sky"
    if code <= 3 then return "Partly cloudy / cloudy"
    if code = 45 or code = 48 then return "Fog"
    if code >= 51 and code <= 57 then return "Drizzle"
    if code >= 61 and code <= 67 then return "Rain"
    if code >= 71 and code <= 77 then return "Snow"
    if code >= 80 and code <= 82 then return "Rain showers"
    if code = 85 or code = 86 then return "Snow showers"
    if code >= 95 then return "Thunderstorms"
    return "Conditions unavailable"
end function

function WeatherNumber(value as Dynamic, unit as String) as String
    if value = invalid then return "--" + unit
    return Int(value + 0.5).ToStr() + unit
end function

function WeatherLines(data as Dynamic) as String
    if type(data) <> "roAssociativeArray" then return "Loading weather…"
    current = data.current
    if type(current) <> "roAssociativeArray" then return "Weather unavailable. Check the location in GlzHub."
    output = Text(data.place) + Chr(10) + Chr(10)
    output += WeatherNumber(current.temperature_2m, "°F") + "   " + WeatherCondition(current.weather_code) + Chr(10)
    output += "Feels like " + WeatherNumber(current.apparent_temperature, "°F") + "   Humidity " + WeatherNumber(current.relative_humidity_2m, "%") + "   Wind " + WeatherNumber(current.wind_speed_10m, " mph") + Chr(10) + Chr(10)
    daily = data.daily
    if type(daily) = "roAssociativeArray"
        if type(daily.time) = "roArray"
            for i = 0 to daily.time.Count() - 1
                if i >= 5 then exit for
                output += Text(daily.time[i]) + "   " + WeatherNumber(daily.temperature_2m_max[i], "°") + " / " + WeatherNumber(daily.temperature_2m_min[i], "°")
                output += "   Rain " + WeatherNumber(daily.precipitation_probability_max[i], "%") + "   " + WeatherCondition(daily.weather_code[i]) + Chr(10)
            end for
        end if
    end if
    return output + Chr(10) + "Forecast: Open-Meteo.com · Times and dates follow the forecast location."
end function

function ChannelKey(channel as Dynamic) as String
    if type(channel) <> "roAssociativeArray" then return ""
    id = Text(channel.id).Trim()
    if id <> "" then return LCase(id)
    url = Text(channel.url).Trim()
    if url <> "" then return LCase(url)
    return LCase(Text(channel.title).Trim())
end function

function ParseIdList(raw as Dynamic) as Object
    result = []
    seen = {}
    source = Text(raw).Trim()
    if source = "" then return result
    items = invalid
    if Left(source, 1) = "["
        parsed = ParseJson(source)
        if type(parsed) = "roArray" then items = parsed
    end if
    if items = invalid then items = source.Split(",")
    for each entry in items
        key = LCase(Text(entry).Trim())
        if key <> "" and not seen.DoesExist(key)
            seen[key] = true
            result.Push(key)
        end if
    end for
    return result
end function

function SerializeIdList(list as Dynamic) as String
    clean = []
    seen = {}
    if type(list) = "roArray"
        for each entry in list
            key = LCase(Text(entry).Trim())
            if key <> "" and not seen.DoesExist(key)
                seen[key] = true
                clean.Push(key)
            end if
        end for
    end if
    return FormatJson(clean)
end function

function IsFavoriteChannel(favorites as Dynamic, key as String) as Boolean
    norm = LCase(Text(key).Trim())
    if norm = "" or type(favorites) <> "roArray" then return false
    for each entry in favorites
        if LCase(Text(entry).Trim()) = norm then return true
    end for
    return false
end function

function ToggleFavoriteChannel(favorites as Dynamic, key as String) as Object
    norm = LCase(Text(key).Trim())
    result = []
    seen = {}
    removed = false
    if type(favorites) = "roArray"
        for each entry in favorites
            val = LCase(Text(entry).Trim())
            if val <> "" and not seen.DoesExist(val)
                seen[val] = true
                if val = norm
                    removed = true
                else
                    result.Push(val)
                end if
            end if
        end for
    end if
    if norm <> "" and not removed then result.Push(norm)
    return result
end function

function RecordRecentChannel(recents as Dynamic, key as String, maxItems = 10 as Integer) as Object
    if maxItems <= 0 then maxItems = 10
    norm = LCase(Text(key).Trim())
    result = []
    seen = {}
    if norm <> ""
        result.Push(norm)
        seen[norm] = true
    end if
    if type(recents) = "roArray"
        for each entry in recents
            if result.Count() >= maxItems then exit for
            val = LCase(Text(entry).Trim())
            if val <> "" and not seen.DoesExist(val)
                seen[val] = true
                result.Push(val)
            end if
        end for
    end if
    return result
end function

function ResolveChannelsByKeys(channels as Dynamic, keys as Dynamic, maxItems = 0 as Integer) as Object
    result = []
    if type(channels) <> "roArray" or type(keys) <> "roArray" then return result
    byKey = {}
    for each ch in channels
        if type(ch) = "roAssociativeArray" and ch.isMovie <> true
            k = ChannelKey(ch)
            if k <> "" and not byKey.DoesExist(k) then byKey[k] = ch
            urlKey = LCase(Text(ch.url).Trim())
            if urlKey <> "" and not byKey.DoesExist(urlKey) then byKey[urlKey] = ch
        end if
    end for
    addedUrls = {}
    addedKeys = {}
    for each rawKey in keys
        if maxItems > 0 and result.Count() >= maxItems then exit for
        norm = LCase(Text(rawKey).Trim())
        if norm <> "" and byKey.DoesExist(norm) and not addedKeys.DoesExist(norm)
            ch = byKey[norm]
            urlKey = LCase(Text(ch.url).Trim())
            if urlKey = "" or not addedUrls.DoesExist(urlKey)
                result.Push(ch)
                addedKeys[norm] = true
                if urlKey <> "" then addedUrls[urlKey] = true
            end if
        end if
    end for
    return result
end function

function ShouldShowFirstRun(firstRunDone as Dynamic, token as Dynamic) as Boolean
    if Text(firstRunDone).Trim() = "1" then return false
    if Text(token).Trim() <> "" then return false
    return true
end function

function FirstRunPairingStatus(code as Dynamic, errorMessage as Dynamic, isPaired as Boolean, deviceName = "" as Dynamic) as Object
    if isPaired
        name = Text(deviceName).Trim()
        if name = "" then name = "Roku TV"
        return {
            codeText: "PAIRED"
            statusText: "Already paired with GLZ Hub as " + name + ". Choose Refresh Code to pair again, or Skip to continue."
        }
    end if
    cleanCode = Text(code).Trim()
    cleanErr = Text(errorMessage).Trim()
    if cleanErr <> ""
        if cleanCode = "" then cleanCode = "…"
        return { codeText: cleanCode, statusText: cleanErr }
    end if
    if cleanCode <> ""
        return { codeText: cleanCode, statusText: "Waiting for approval on GLZ Hub…" }
    end if
    return { codeText: "Loading…", statusText: "Requesting pairing code from GLZ Hub…" }
end function

function FirstRunReadySummary(deviceName as Dynamic, channelCount as Integer, radioCount as Integer, isPaired as Boolean) as Object
    if not isPaired
        return {
            deviceLine: "Not yet paired with GLZ Hub"
            countsLine: "You can pair this Roku anytime from Settings."
        }
    end if
    name = Text(deviceName).Trim()
    if name = "" then name = "Roku TV"
    if channelCount < 0 then channelCount = 0
    if radioCount < 0 then radioCount = 0
    chLabel = "Live Channels"
    if channelCount = 1 then chLabel = "Live Channel"
    radioLabel = "Radio Stations"
    if radioCount = 1 then radioLabel = "Radio Station"
    return {
        deviceLine: "Connected to GLZ Hub · " + name
        countsLine: channelCount.ToStr() + " " + chLabel + "  ·  " + radioCount.ToStr() + " " + radioLabel + " loaded"
    }
end function

function OsdButtonOrder() as Object
    return ["Guide", "Info", "CC", "Audio", "Apps", "Multi-View", "Favorite", "Sleep"]
end function

function ChannelSurfDwellSeconds() as Float
    return 9.0
end function

function WrapChannelIndex(currentIndex as Integer, delta as Integer, total as Integer) as Integer
    if total <= 0 then return -1
    if currentIndex < 0 or currentIndex >= total then currentIndex = 0
    target = (currentIndex + delta) mod total
    if target < 0 then target += total
    return target
end function

function NextSleepTimerMinutes(currentMinutes as Integer) as Integer
    if currentMinutes < 15 then return 15
    if currentMinutes < 30 then return 30
    if currentMinutes < 60 then return 60
    if currentMinutes < 90 then return 90
    return 0
end function

function SleepTimerLabel(minutes as Integer) as String
    if minutes <= 0 then return "Sleep"
    return "Sleep " + minutes.ToStr() + "m"
end function

function NormalizeRokuHexColor(raw as Dynamic, fallback as String) as String
    val = Text(raw).Trim()
    if val = "" then return fallback
    if Left(val, 1) = "#" then val = Mid(val, 2)
    if Left(LCase(val), 2) = "0x" then val = Mid(val, 3)
    if Len(val) = 6 then return "0x" + UCase(val) + "FF"
    if Len(val) = 8 then return "0x" + UCase(val)
    return fallback
end function

function DefaultEntertainmentApps() as Object
    return [
        { id: "netflix", name: "Netflix", subtitle: "Movies & Series", badge: "STREAMING", accent: "0xE50914FF", artwork: "", channelId: "12" }
        { id: "youtube", name: "YouTube", subtitle: "Videos & Live", badge: "VIDEO", accent: "0xCC0000FF", artwork: "", channelId: "837" }
        { id: "disney", name: "Disney+", subtitle: "Disney · Pixar · Marvel", badge: "STREAMING", accent: "0x113CCFFF", artwork: "", channelId: "291097" }
        { id: "prime", name: "Prime Video", subtitle: "Amazon Originals", badge: "STREAMING", accent: "0x00A8E1FF", artwork: "", channelId: "13" }
        { id: "max", name: "Max", subtitle: "HBO · Warner Bros.", badge: "STREAMING", accent: "0x002BE7FF", artwork: "", channelId: "61322" }
        { id: "hulu", name: "Hulu", subtitle: "TV & Originals", badge: "STREAMING", accent: "0x1CE783FF", artwork: "", channelId: "2285" }
        { id: "appletv", name: "Apple TV", subtitle: "Apple Originals", badge: "STREAMING", accent: "0x1E293BFF", artwork: "", channelId: "551012" }
        { id: "paramount", name: "Paramount+", subtitle: "Live Sports & Movies", badge: "STREAMING", accent: "0x0064FFFF", artwork: "", channelId: "31440" }
        { id: "peacock", name: "Peacock", subtitle: "NBC · Live Sports", badge: "STREAMING", accent: "0x1E1B4BFF", artwork: "", channelId: "593099" }
        { id: "spotify", name: "Spotify", subtitle: "Music & Podcasts", badge: "MUSIC", accent: "0x1DB954FF", artwork: "", channelId: "22297" }
    ]
end function

function ResolveEntertainmentApps(config as Dynamic) as Object
    defaults = DefaultEntertainmentApps()
    if type(config) <> "roAssociativeArray" then return defaults
    rawApps = config.entertainmentApps
    if type(rawApps) <> "roArray" or rawApps.Count() = 0 then return defaults
    palette = ["0xE50914FF", "0x113CCFFF", "0x00A8E1FF", "0x002BE7FF", "0x1CE783FF", "0x0064FFFF", "0x1DB954FF", "0x7C3AEDFF"]
    resolved = []
    idx = 0
    for each entry in rawApps
        if type(entry) = "roAssociativeArray"
            name = Text(entry.name).Trim()
            if name = "" then name = Text(entry.title).Trim()
            if name <> ""
                artwork = Text(entry.bannerUrl).Trim()
                if not IsWebUrl(artwork) then artwork = Text(entry.artworkUrl).Trim()
                if not IsWebUrl(artwork) then artwork = Text(entry.posterUrl).Trim()
                if not IsWebUrl(artwork) then artwork = Text(entry.logoUrl).Trim()
                if not IsWebUrl(artwork) then artwork = Text(entry.iconUrl).Trim()
                if not IsWebUrl(artwork) then artwork = ""
                subtitle = Text(entry.subtitle).Trim()
                if subtitle = "" then subtitle = Text(entry.category, "Entertainment App").Trim()
                badge = UCase(Text(entry.badge, "APP").Trim())
                fallbackAccent = palette[idx mod palette.Count()]
                accent = NormalizeRokuHexColor(entry.accentColor, NormalizeRokuHexColor(entry.accent, NormalizeRokuHexColor(entry.color, fallbackAccent)))
                chId = Text(entry.rokuChannelId).Trim()
                if chId = "" then chId = Text(entry.channelId).Trim()
                resolved.Push({
                    id: LCase(Text(entry.id, name))
                    name: name
                    subtitle: subtitle
                    badge: badge
                    accent: accent
                    artwork: artwork
                    channelId: chId
                    streamUrl: Text(entry.streamUrl).Trim()
                })
                idx++
            end if
        end if
    end for
    if resolved.Count() = 0 then return defaults
    return resolved
end function

function TopNavTabs() as Object
    return ["Home", "Guide", "Sports", "Apps", "Movies", "Radio", "Weather", "Settings"]
end function

function TopNavViews() as Object
    return ["home", "guide", "sports", "apps", "movies", "radio", "weather", "settings"]
end function

function SportsFilterChips() as Object
    return ["ALL", "LIVE", "NBA", "NFL", "MLB", "NHL", "NCAA"]
end function

function ParseIsoSeconds(iso as String) as Integer
    s = iso.Trim()
    if Len(s) < 16 then return 0
    if Mid(s, 5, 1) <> "-" or Mid(s, 8, 1) <> "-" then return 0
    y = Int(Val(Mid(s, 1, 4)))
    mo = Int(Val(Mid(s, 6, 2)))
    d = Int(Val(Mid(s, 9, 2)))
    hh = Int(Val(Mid(s, 12, 2)))
    mi = Int(Val(Mid(s, 15, 2)))
    ss = 0
    if Len(s) >= 19 and Mid(s, 17, 1) = ":" then ss = Int(Val(Mid(s, 18, 2)))
    if y < 1970 or mo < 1 or mo > 12 or d < 1 or d > 31 then return 0
    if mo <= 2
        y = y - 1
        mo = mo + 12
    end if
    era = Int(y / 400)
    yoe = y - era * 400
    doy = Int((153 * (mo - 3) + 2) / 5) + d - 1
    doe = yoe * 365 + Int(yoe / 4) - Int(yoe / 100) + doy
    days = era * 146097 + doe - 719468
    return days * 86400 + hh * 3600 + mi * 60 + ss
end function

function SportsTeamDisplay(rank as Integer, shortName as String) as String
    if rank >= 1 and rank <= 25 then return "#" + rank.ToStr() + " " + shortName
    return shortName
end function

function ScoreboardRowHeadline(game as Dynamic) as String
    if type(game) <> "roAssociativeArray" then return ""
    awayLabel = SportsTeamDisplay(game.awayRank, Text(game.awayName, Text(game.awayAbbr)))
    homeLabel = SportsTeamDisplay(game.homeRank, Text(game.homeName, Text(game.homeAbbr)))
    if Text(game.state) = "pre"
        return awayLabel + " @ " + homeLabel
    end if
    return awayLabel + " " + Text(game.awayScore, "0") + " – " + homeLabel + " " + Text(game.homeScore, "0")
end function

function ScoreboardTeamAbbr(game as Dynamic, isHome as Boolean) as String
    if type(game) <> "roAssociativeArray" then return ""
    if isHome
        code = Text(game.homeAbbr).Trim()
        if code = "" then code = Text(game.homeName).Trim()
    else
        code = Text(game.awayAbbr).Trim()
        if code = "" then code = Text(game.awayName).Trim()
    end if
    return UCase(code)
end function

function FormatScoreboardPeriod(period as Integer, subLeague as String, league as String) as String
    if period <= 0 then return ""
    sl = UCase(subLeague.Trim())
    lg = UCase(league.Trim())
    if sl = "NHL" or lg = "NHL"
        if period <= 3 then return "P" + period.ToStr()
        if period = 4 then return "OT"
        return (period - 3).ToStr() + "OT"
    else if sl = "NCAAB"
        if period = 1 then return "1H"
        if period = 2 then return "2H"
        if period = 3 then return "OT"
        return (period - 2).ToStr() + "OT"
    else if sl = "MLB" or lg = "MLB"
        return period.ToStr()
    end if
    if period <= 4 then return "Q" + period.ToStr()
    if period = 5 then return "OT"
    return (period - 4).ToStr() + "OT"
end function

function StripTimezoneSuffix(raw as String) as String
    val = raw.Trim()
    for each tz in [" EST", " EDT", " CST", " CDT", " MST", " MDT", " PST", " PDT", " ET", " CT", " MT", " PT"]
        if Len(val) > Len(tz) and UCase(Right(val, Len(tz))) = tz
            val = Left(val, Len(val) - Len(tz)).Trim()
            exit for
        end if
    end for
    return val
end function

function FormatScoreboardClockPeriod(game as Dynamic) as String
    if type(game) <> "roAssociativeArray" then return ""
    st = LCase(Text(game.state))
    detail = Text(game.statusDetail).Trim()
    detailUp = UCase(detail)
    sl = UCase(Text(game.subLeague))
    lg = UCase(Text(game.league))
    if st = "post"
        if Instr(1, detailUp, "OT") > 0 then return "FINAL/OT"
        return "FINAL"
    end if
    if st = "pre"
        if game.startTime <> invalid and (type(game.startTime) = "Integer" or type(game.startTime) = "roInt") and game.startTime > 0
            cl = ClockLabel(game.startTime)
            if cl <> "" then return cl
        end if
        if detail <> ""
            dashIdx = Instr(1, detail, " - ")
            if dashIdx > 0 then detail = Mid(detail, dashIdx + 3).Trim()
            cleaned = StripTimezoneSuffix(detail)
            if cleaned <> "" then return cleaned
        end if
        return "SOON"
    end if
    if Instr(1, detailUp, "HALF") > 0 then return "HALF"
    if sl = "MLB" or lg = "MLB"
        if detailUp <> ""
            compact = detailUp.Replace("TH", "").Replace("ST", "").Replace("ND", "").Replace("RD", "").Trim()
            return compact
        end if
        return "LIVE"
    end if
    clock = Text(game.displayClock).Trim()
    period = 0
    if game.period <> invalid and (type(game.period) = "Integer" or type(game.period) = "roInt")
        period = game.period
    end if
    if clock <> "" and period > 0
        pLabel = FormatScoreboardPeriod(period, sl, lg)
        if pLabel <> "" then return clock + " " + pLabel
        return clock
    end if
    if detail <> ""
        dashIdx = Instr(1, detail, " - ")
        if dashIdx > 0
            leftPart = Left(detail, dashIdx - 1).Trim()
            rightPart = Mid(detail, dashIdx + 3).Trim()
            clkPart = ""
            perPart = ""
            if Instr(1, leftPart, ":") > 0
                clkPart = leftPart : perPart = rightPart
            else if Instr(1, rightPart, ":") > 0
                clkPart = rightPart : perPart = leftPart
            end if
            if clkPart <> "" and perPart <> ""
                pUp = UCase(perPart)
                pNum = Val(perPart)
                if pNum > 0
                    pLabel = FormatScoreboardPeriod(Int(pNum), sl, lg)
                    if pLabel <> "" then return clkPart + " " + pLabel
                else if Instr(1, pUp, "OT") > 0
                    return clkPart + " " + pUp
                end if
                return clkPart + " " + perPart
            end if
        end if
        return detail
    end if
    return "LIVE"
end function

function FormatScoreboardLine(game as Dynamic) as String
    if type(game) <> "roAssociativeArray" then return ""
    awayCode = ScoreboardTeamAbbr(game, false)
    homeCode = ScoreboardTeamAbbr(game, true)
    st = LCase(Text(game.state))
    clockPart = FormatScoreboardClockPeriod(game)
    if st = "pre"
        line = awayCode + " @ " + homeCode
        if clockPart <> "" then line += "  " + clockPart
        return line
    end if
    line = awayCode + " " + Text(game.awayScore, "0") + " - " + Text(game.homeScore, "0") + " " + homeCode
    if clockPart <> "" then line += "  " + clockPart
    return line
end function

function FormatScoreboardChannelBadge(game as Dynamic, matchedCh as Dynamic) as String
    if type(matchedCh) = "roAssociativeArray"
        num = Text(matchedCh.number).Trim()
        chTitle = Text(matchedCh.title).Trim()
        if num <> "" then return "▶ CH " + num + " · " + chTitle
        return "▶ " + chTitle
    end if
    net = ""
    if type(game) = "roAssociativeArray" then net = Text(game.primaryBroadcast).Trim()
    if net <> "" then return net + " · Open Guide"
    return "Scoreboard · Open Guide"
end function

function IsFreshSportsGame(game as Dynamic, now as Integer) as Boolean
    if type(game) <> "roAssociativeArray" then return false
    if now <= 0 then return true
    startTime = 0
    if game.startTime <> invalid and (type(game.startTime) = "Integer" or type(game.startTime) = "roInt")
        startTime = game.startTime
    end if
    if startTime <= 0 then return true
    st = LCase(Text(game.state))
    if st = "in"
        return (now - startTime) <= 86400 and (startTime - now) <= 21600
    else if st = "post"
        return (now - startTime) <= 64800 and (startTime - now) <= 21600
    else if st = "pre"
        return startTime >= (now - 21600) and startTime <= (now + 129600)
    end if
    return false
end function

function FilterFreshSportsGames(games as Object, now as Integer) as Object
    fresh = []
    if type(games) <> "roArray" then return fresh
    for each g in games
        if IsFreshSportsGame(g, now) then fresh.Push(g)
    end for
    return fresh
end function

function FilterSportsGamesByChip(games as Object, chip as String) as Object
    result = []
    if type(games) <> "roArray" then return result
    c = UCase(chip.Trim())
    if c = "" or c = "ALL"
        for each g in games
            result.Push(g)
        end for
        return result
    end if
    for each g in games
        if type(g) = "roAssociativeArray"
            if c = "LIVE"
                if LCase(Text(g.state)) = "in" then result.Push(g)
            else if UCase(Text(g.league)) = c or UCase(Text(g.subLeague)) = c
                result.Push(g)
            end if
        end if
    end for
    return result
end function

function ParseEspnScoreboard(rawJson as String, league as String, subLeague as String) as Object
    games = []
    if rawJson = "" then return games
    root = ParseJson(rawJson)
    if type(root) <> "roAssociativeArray" then return games
    events = root.events
    if type(events) <> "roArray" then return games
    for each ev in events
        if type(ev) = "roAssociativeArray" and type(ev.competitions) = "roArray" and ev.competitions.Count() > 0
            comp = ev.competitions[0]
            if type(comp) = "roAssociativeArray" and type(comp.competitors) = "roArray" and comp.competitors.Count() >= 2
                away = invalid
                home = invalid
                for each c in comp.competitors
                    if type(c) = "roAssociativeArray"
                        if Text(c.homeAway) = "away" then away = c
                        if Text(c.homeAway) = "home" then home = c
                    end if
                end for
                if away = invalid then away = comp.competitors[1]
                if home = invalid then home = comp.competitors[0]
                if type(away) = "roAssociativeArray" and type(home) = "roAssociativeArray"
                    stState = "pre"
                    stDetail = ""
                    dispClock = ""
                    perVal = 0
                    if type(ev.status) = "roAssociativeArray"
                        dispClock = Text(ev.status.displayClock).Trim()
                        if ev.status.period <> invalid and (type(ev.status.period) = "Integer" or type(ev.status.period) = "roInt")
                            perVal = ev.status.period
                        end if
                        if type(ev.status.type) = "roAssociativeArray"
                            stState = LCase(Text(ev.status.type.state, "pre"))
                            stDetail = Text(ev.status.type.shortDetail, Text(ev.status.type.detail))
                        end if
                    end if
                    startSec = ParseIsoSeconds(Text(ev.date))
                    if startSec = 0 then startSec = ParseIsoSeconds(Text(comp.date))
                    broadcasts = []
                    seenNet = {}
                    if type(comp.broadcasts) = "roArray"
                        for each b in comp.broadcasts
                            if type(b) = "roAssociativeArray" and type(b.names) = "roArray"
                                for each bName in b.names
                                    clean = Text(bName).Trim()
                                    if clean <> "" and not seenNet.DoesExist(UCase(clean))
                                        seenNet[UCase(clean)] = true
                                        broadcasts.Push(clean)
                                    end if
                                end for
                            end if
                        end for
                    end if
                    if type(comp.geoBroadcasts) = "roArray"
                        for each gb in comp.geoBroadcasts
                            if type(gb) = "roAssociativeArray" and type(gb.media) = "roAssociativeArray"
                                clean = Text(gb.media.shortName).Trim()
                                if clean <> "" and not seenNet.DoesExist(UCase(clean))
                                    seenNet[UCase(clean)] = true
                                    broadcasts.Push(clean)
                                end if
                            end if
                        end for
                    end if
                    awayTeam = away.team
                    homeTeam = home.team
                    if type(awayTeam) = "roAssociativeArray" and type(homeTeam) = "roAssociativeArray"
                        awayRank = 0
                        if type(away.curatedRank) = "roAssociativeArray" and away.curatedRank.current <> invalid
                            rVal = away.curatedRank.current
                            if rVal >= 1 and rVal <= 25 then awayRank = rVal
                        end if
                        homeRank = 0
                        if type(home.curatedRank) = "roAssociativeArray" and home.curatedRank.current <> invalid
                            rVal = home.curatedRank.current
                            if rVal >= 1 and rVal <= 25 then homeRank = rVal
                        end if
                        primaryB = ""
                        if broadcasts.Count() > 0 then primaryB = broadcasts[0]
                        game = {
                            id: subLeague + ":" + Text(ev.id)
                            league: league
                            subLeague: subLeague
                            state: stState
                            statusDetail: stDetail
                            displayClock: dispClock
                            period: perVal
                            startTime: startSec
                            awayName: Text(awayTeam.shortDisplayName, Text(awayTeam.name, Text(awayTeam.abbreviation)))
                            awayAbbr: Text(awayTeam.abbreviation)
                            awayFull: Text(awayTeam.displayName, Text(awayTeam.location))
                            awayScore: Text(away.score, "0")
                            awayLogo: Text(awayTeam.logo)
                            awayRank: awayRank
                            homeName: Text(homeTeam.shortDisplayName, Text(homeTeam.name, Text(homeTeam.abbreviation)))
                            homeAbbr: Text(homeTeam.abbreviation)
                            homeFull: Text(homeTeam.displayName, Text(homeTeam.location))
                            homeScore: Text(home.score, "0")
                            homeLogo: Text(homeTeam.logo)
                            homeRank: homeRank
                            broadcasts: broadcasts
                            primaryBroadcast: primaryB
                        }
                        game["headline"] = ScoreboardRowHeadline(game)
                        games.Push(game)
                    end if
                end if
            end if
        end if
    end for
    return games
end function

function SportsGamePriority(game as Dynamic) as Integer
    if type(game) <> "roAssociativeArray" then return 0
    score = 0
    st = Text(game.state)
    if st = "in"
        score += 1000
    else if st = "pre"
        score += 500
    else
        score += 100
    end if
    if Text(game.primaryBroadcast) <> "" then score += 50
    if game.awayRank > 0 or game.homeRank > 0 then score += 30
    return score
end function

function SortSportsGames(games as Object) as Object
    if type(games) <> "roArray" then return []
    sorted = []
    for each g in games
        sorted.Push(g)
    end for
    ' Simple insertion sort (small list, deterministic across Roku & brs)
    for i = 1 to sorted.Count() - 1
        cur = sorted[i]
        curP = SportsGamePriority(cur)
        j = i - 1
        while j >= 0 and SportsGamePriority(sorted[j]) < curP
            sorted[j + 1] = sorted[j]
            j--
        end while
        sorted[j + 1] = cur
    end for
    return sorted
end function

function IsLiveEventChannel(channel as Dynamic) as Boolean
    if type(channel) <> "roAssociativeArray" then return false
    if Text(channel.eventTitle).Trim() <> "" then return true
    grp = UCase(Text(channel.group))
    if Instr(1, grp, "EVENT") > 0 or Instr(1, grp, "PPV") > 0 then return true
    num = Text(channel.number)
    if Left(num, 3) = "31-" or Left(num, 3) = "30-" or Left(num, 3) = "29-" then return true
    return false
end function

function IsPlaceholderEventText(rawText as String) as Boolean
    t = UCase(rawText.Trim())
    if t = "" then return true
    for each bad in ["NO EVENT", "OFFLINE", "NO SIGNAL", "COMING SOON", "STANDBY", "TEST FEED", "2098-12-31", "2099-12-31", "24/7", "TBD", "TBA"]
        if Instr(1, t, bad) > 0 then return true
    end for
    for each exact in ["SPORTS PPV", "LIVE EVENT", "LIVE EVENTS", "PPV", "NBA", "NFL", "MLB", "NHL", "ESPN+", "UFC"]
        if t = exact then return true
    end for
    ' Catch numbered placeholders like "NBA 13", "MLB 04", "SPORTS PPV 2"
    for each prefix in ["NBA ", "NFL ", "MLB ", "NHL ", "MLS ", "NCAA ", "ESPN+ ", "PPV ", "EVENT ", "SPORTS PPV "]
        if Left(t, Len(prefix)) = prefix
            rest = Mid(t, Len(prefix) + 1).Trim()
            if rest <> "" and Val(rest) > 0 and Instr(1, rest, "VS") = 0 and Instr(1, rest, "@") = 0 and Instr(1, rest, ":") = 0
                return true
            end if
        end if
    end for
    return false
end function

function IsValidLiveEventChannel(channel as Dynamic, now as Integer) as Boolean
    if not IsLiveEventChannel(channel) then return false
    if Text(channel.url).Trim() = "" then return false
    if channel.eventEnd <> invalid and channel.eventEnd > 0 and channel.eventEnd < now - 1800
        return false
    end if
    evTitle = Text(channel.eventTitle).Trim()
    chTitle = Text(channel.title).Trim()
    if evTitle <> ""
        if IsPlaceholderEventText(evTitle) then return false
        return true
    end if
    if IsPlaceholderEventText(chTitle) then return false
    return true
end function

function SportsWordContains(haystackUpper as String, tokenUpper as String) as Boolean
    if tokenUpper = "" or Len(tokenUpper) < 2 then return false
    hitIdx = Instr(1, haystackUpper, tokenUpper)
    while hitIdx > 0
        beforeOk = (hitIdx = 1)
        if not beforeOk
            bc = Mid(haystackUpper, hitIdx - 1, 1)
            beforeOk = not ((bc >= "A" and bc <= "Z") or (bc >= "0" and bc <= "9"))
        end if
        afterIdx = hitIdx + Len(tokenUpper)
        afterOk = (afterIdx > Len(haystackUpper))
        if not afterOk
            ac = Mid(haystackUpper, afterIdx, 1)
            afterOk = not ((ac >= "A" and ac <= "Z") or (ac >= "0" and ac <= "9"))
        end if
        if beforeOk and afterOk then return true
        hitIdx = Instr(hitIdx + 1, haystackUpper, tokenUpper)
    end while
    return false
end function

function SportsGameTeamsMatch(textUpper as String, game as Dynamic) as Boolean
    if type(game) <> "roAssociativeArray" then return false
    awayHit = SportsWordContains(textUpper, UCase(Text(game.awayName))) or SportsWordContains(textUpper, UCase(Text(game.awayFull)))
    if not awayHit and Len(Text(game.awayAbbr)) >= 3 then awayHit = SportsWordContains(textUpper, UCase(Text(game.awayAbbr)))
    homeHit = SportsWordContains(textUpper, UCase(Text(game.homeName))) or SportsWordContains(textUpper, UCase(Text(game.homeFull)))
    if not homeHit and Len(Text(game.homeAbbr)) >= 3 then homeHit = SportsWordContains(textUpper, UCase(Text(game.homeAbbr)))
    return awayHit and homeHit
end function

function SportsChannelMatchesNetwork(channel as Dynamic, broadcastName as String) as Boolean
    if type(channel) <> "roAssociativeArray" then return false
    b = UCase(broadcastName.Trim())
    if b = "" then return false
    chText = UCase(Text(channel.title) + " " + Text(channel.callSign) + " " + Text(channel.id))
    if b = "ESPN2" or b = "ESPN 2"
        return SportsWordContains(chText, "ESPN2") or SportsWordContains(chText, "ESPN 2")
    else if b = "ESPNU" or b = "ESPN U"
        return SportsWordContains(chText, "ESPNU") or SportsWordContains(chText, "ESPN U")
    else if b = "ESPNEWS" or b = "ESPN NEWS"
        return SportsWordContains(chText, "ESPNEWS") or SportsWordContains(chText, "ESPN NEWS")
    else if b = "ESPN"
        if Instr(1, chText, "ESPN2") > 0 or Instr(1, chText, "ESPN 2") > 0 or Instr(1, chText, "ESPNU") > 0 or Instr(1, chText, "ESPNEWS") > 0 or Instr(1, chText, "ESPN+") > 0 or Instr(1, chText, "DEPORTES") > 0 then return false
        return SportsWordContains(chText, "ESPN")
    else if b = "FS1" or b = "FOX SPORTS 1"
        return SportsWordContains(chText, "FS1") or SportsWordContains(chText, "FOX SPORTS 1")
    else if b = "FS2" or b = "FOX SPORTS 2"
        return SportsWordContains(chText, "FS2") or SportsWordContains(chText, "FOX SPORTS 2")
    else if b = "FOX"
        if Instr(1, chText, "FOX NEWS") > 0 or Instr(1, chText, "FOX BUSINESS") > 0 or Instr(1, chText, "FOX WEATHER") > 0 or Instr(1, chText, "FS1") > 0 or Instr(1, chText, "FS2") > 0 or Instr(1, chText, "FOX SPORTS") > 0 or Instr(1, chText, "DEPORTES") > 0 then return false
        return SportsWordContains(chText, "FOX") or SportsWordContains(chText, "WOFL") or SportsWordContains(chText, "WNYW") or SportsWordContains(chText, "KTTV")
    else if b = "ABC"
        if Instr(1, chText, "ABC NEWS") > 0 or Instr(1, chText, "SPARK") > 0 then return false
        return SportsWordContains(chText, "ABC") or SportsWordContains(chText, "WFTV") or SportsWordContains(chText, "WABC") or SportsWordContains(chText, "KABC")
    else if b = "CBSSN" or b = "CBS SPORTS NETWORK"
        return SportsWordContains(chText, "CBSSN") or SportsWordContains(chText, "CBS SPORTS")
    else if b = "CBS"
        if Instr(1, chText, "CBS NEWS") > 0 or Instr(1, chText, "CBS SPORTS") > 0 or Instr(1, chText, "CBSSN") > 0 then return false
        return SportsWordContains(chText, "CBS") or SportsWordContains(chText, "WKMG") or SportsWordContains(chText, "WCBS") or SportsWordContains(chText, "KCBS")
    else if b = "NBC"
        if Instr(1, chText, "CNBC") > 0 or Instr(1, chText, "MSNBC") > 0 or Instr(1, chText, "NBC NEWS") > 0 or Instr(1, chText, "NBCSN") > 0 then return false
        return SportsWordContains(chText, "NBC") or SportsWordContains(chText, "WESH") or SportsWordContains(chText, "WNBC") or SportsWordContains(chText, "KNBC")
    else if b = "TNT"
        return SportsWordContains(chText, "TNT")
    else if b = "TBS"
        return SportsWordContains(chText, "TBS")
    else if b = "NBA TV" or b = "NBATV"
        return SportsWordContains(chText, "NBA TV") or SportsWordContains(chText, "NBATV")
    else if b = "NFL NETWORK" or b = "NFLN"
        return SportsWordContains(chText, "NFL NETWORK") or SportsWordContains(chText, "NFLN")
    else if b = "MLB NETWORK" or b = "MLBN"
        return SportsWordContains(chText, "MLB NETWORK") or SportsWordContains(chText, "MLBN")
    else if b = "NHL NETWORK" or b = "NHLN"
        return SportsWordContains(chText, "NHL NETWORK") or SportsWordContains(chText, "NHLN")
    else if b = "BTN" or b = "BIG TEN NETWORK"
        return SportsWordContains(chText, "BTN") or SportsWordContains(chText, "BIG TEN")
    else if b = "SEC NETWORK" or b = "SECN"
        return SportsWordContains(chText, "SEC NETWORK") or SportsWordContains(chText, "SECN")
    else if b = "ACC NETWORK" or b = "ACCN"
        return SportsWordContains(chText, "ACC NETWORK") or SportsWordContains(chText, "ACCN")
    else if b = "CW" or b = "THE CW"
        return SportsWordContains(chText, "CW")
    end if
    return false
end function

function MatchScoreboardChannel(game as Dynamic, channels as Object, summaries as Dynamic, now as Integer) as Dynamic
    if type(game) <> "roAssociativeArray" or type(channels) <> "roArray" then return invalid
    ' Priority 1: Exact team matchup in live event channel or EPG title
    for each ch in channels
        if Text(ch.url).Trim() <> ""
            if not IsLiveEventChannel(ch) or IsValidLiveEventChannel(ch, now)
                prog = CurrentProgramme(ChannelSummary(summaries, Text(ch.id)), now)
                progTitle = ""
                if type(prog) = "roAssociativeArray" then progTitle = Text(prog.title)
                combined = UCase(Text(ch.eventTitle) + " " + Text(ch.title) + " " + progTitle)
                if SportsGameTeamsMatch(combined, game) then return ch
            end if
        end if
    end for
    ' Priority 2: Linear broadcast channel matching ESPN network + EPG confirmation bonus
    if type(game.broadcasts) <> "roArray" or game.broadcasts.Count() = 0 then return invalid
    bestCh = invalid
    bestScore = -999
    for bIdx = 0 to game.broadcasts.Count() - 1
        net = Text(game.broadcasts[bIdx])
        baseBonus = (10 - bIdx) * 10
        if baseBonus < 10 then baseBonus = 10
        for each ch in channels
            if Text(ch.url).Trim() <> "" and not IsLiveEventChannel(ch)
                if SportsChannelMatchesNetwork(ch, net)
                    score = baseBonus
                    prog = CurrentProgramme(ChannelSummary(summaries, Text(ch.id)), now)
                    if type(prog) = "roAssociativeArray"
                        pUpper = UCase(Text(prog.title))
                        if SportsGameTeamsMatch(pUpper, game) then score += 120
                        if Instr(1, pUpper, "FOOTBALL") > 0 or Instr(1, pUpper, "BASKETBALL") > 0 or Instr(1, pUpper, "BASEBALL") > 0 or Instr(1, pUpper, "HOCKEY") > 0 or Instr(1, pUpper, "NBA") > 0 or Instr(1, pUpper, "NFL") > 0 or Instr(1, pUpper, "MLB") > 0 or Instr(1, pUpper, "NHL") > 0 or Instr(1, pUpper, "BIG NOON") > 0
                            score += 50
                        end if
                        if Text(game.state) = "in" and (Instr(1, pUpper, "PAID PROGRAM") > 0 or Instr(1, pUpper, "LOCAL NEWS") > 0)
                            score -= 60
                        end if
                    end if
                    if score > bestScore
                        bestScore = score
                        bestCh = ch
                    end if
                end if
            end if
        end for
    end for
    return bestCh
end function

function ResolveChannelShowLine(channel as Dynamic, summaries as Dynamic, games as Object, now as Integer) as String
    if type(channel) <> "roAssociativeArray" then return "No programme information"
    current = CurrentProgramme(ChannelSummary(summaries, Text(channel.id)), now)
    rawTitle = ""
    if type(current) = "roAssociativeArray" then rawTitle = Text(current.title).Trim()
    if rawTitle = "" then rawTitle = Text(channel.eventTitle).Trim()
    if type(games) = "roArray" and games.Count() > 0
        inspectUpper = UCase(Text(channel.eventTitle) + " " + Text(channel.title) + " " + rawTitle)
        for each g in games
            if Text(g.state) <> "post" and SportsGameTeamsMatch(inspectUpper, g)
                detail = Text(g.statusDetail)
                if detail <> "" then return g.headline + " · " + detail
                return g.headline
            end if
        end for
        rawUpper = UCase(rawTitle)
        isGeneric = (rawTitle = "" or Instr(1, rawUpper, "COLLEGE FOOTBALL") > 0 or Instr(1, rawUpper, "COLLEGE BASKETBALL") > 0 or Instr(1, rawUpper, "NBA BASKETBALL") > 0 or Instr(1, rawUpper, "NFL FOOTBALL") > 0 or Instr(1, rawUpper, "MLB BASEBALL") > 0 or Instr(1, rawUpper, "NHL HOCKEY") > 0 or Instr(1, rawUpper, "BIG NOON") > 0 or IsPlaceholderEventText(rawTitle))
        if isGeneric
            for each g in games
                if Text(g.state) = "in" and type(g.broadcasts) = "roArray"
                    for each b in g.broadcasts
                        if SportsChannelMatchesNetwork(channel, Text(b))
                            detail = Text(g.statusDetail)
                            if detail <> "" then return g.headline + " · " + detail
                            return g.headline
                        end if
                    end for
                end if
            end for
        end if
    end if
    if type(current) = "roAssociativeArray" then return ProgrammeLine(current)
    if rawTitle <> "" then return rawTitle
    return "No programme information"
end function

' Cloud Sync helpers: Favorites, Continue Watching / VOD Resume & Show Reminders
function ToDouble(value as Dynamic) as Double
    t = type(value)
    if t = "Double" or t = "roDouble" or t = "Float" or t = "roFloat" or t = "Integer" or t = "roInt" or t = "LongInteger" or t = "roLongInteger"
        return value * 1.0#
    end if
    if t = "String" or t = "roString"
        s = value.Trim()
        if s <> "" then return Val(s) * 1.0#
    end if
    return 0.0#
end function

function ToIntSafe(value as Dynamic) as Integer
    d = ToDouble(value)
    if d <= 0.0# then return 0
    if d >= 2147483647.0# then return 2147483647
    return Int(d)
end function

function MergeFavoriteLists(localFavs as Dynamic, cloudFavs as Dynamic) as Object
    result = []
    seen = {}
    if type(localFavs) = "roArray"
        for each entry in localFavs
            if result.Count() >= 300 then exit for
            key = LCase(Text(entry).Trim())
            if key <> "" and not seen.DoesExist(key)
                seen[key] = true
                result.Push(key)
            end if
        end for
    end if
    if type(cloudFavs) = "roArray"
        for each entry in cloudFavs
            if result.Count() >= 300 then exit for
            key = LCase(Text(entry).Trim())
            if key <> "" and not seen.DoesExist(key)
                seen[key] = true
                result.Push(key)
            end if
        end for
    end if
    return result
end function

function BuildFavoritesSyncPayload(favorites as Dynamic, mode = "replace" as String) as String
    clean = []
    seen = {}
    if type(favorites) = "roArray"
        for each entry in favorites
            if clean.Count() >= 300 then exit for
            key = LCase(Text(entry).Trim())
            if key <> "" and not seen.DoesExist(key)
                seen[key] = true
                clean.Push(key)
            end if
        end for
    end if
    payload = {}
    payload["favorites"] = clean
    payload["favoritesMode"] = mode
    return FormatJson(payload)
end function

function CleanVodMovieId(rawKey as Dynamic) as String
    s = Text(rawKey).Trim()
    if Left(LCase(s), 6) = "movie:" then s = Mid(s, 7).Trim()
    if Len(s) > 80 then s = Left(s, 80)
    return s
end function

function MovieIdFromChannel(movie as Dynamic) as String
    if type(movie) <> "roAssociativeArray" then return ""
    id = CleanVodMovieId(movie.id)
    if id <> "" then return id
    return CleanVodMovieId(movie.title)
end function

function FormatResumeTime(positionSec as Integer) as String
    sec = positionSec
    if sec < 0 then sec = 0
    hours = Int(sec / 3600)
    remSec = sec mod 3600
    mins = Int(remSec / 60)
    secs = remSec mod 60
    sStr = secs.ToStr()
    if Len(sStr) = 1 then sStr = "0" + sStr
    mStr = mins.ToStr()
    if Len(mStr) = 1 then mStr = "0" + mStr
    if hours > 0
        return hours.ToStr() + ":" + mStr + ":" + sStr
    end if
    return mStr + ":" + sStr
end function

function IsVodCompleted(positionSec as Integer, durationSec as Integer) as Boolean
    if durationSec > 0 and (positionSec * 1.0 / durationSec) >= 0.94 then return true
    return false
end function

function SanitizeVodEntry(raw as Dynamic, keepCompleted = false as Boolean) as Dynamic
    if type(raw) <> "roAssociativeArray" then return invalid
    posVal = raw["positionSec"]
    if posVal = invalid then posVal = raw["position_sec"]
    posSec = ToIntSafe(posVal)
    durVal = raw["durationSec"]
    if durVal = invalid then durVal = raw["duration_sec"]
    dur = ToIntSafe(durVal)
    updVal = raw["updatedAt"]
    if updVal = invalid then updVal = raw["updated_at"]
    upd = ToDouble(updVal)
    doneFlag = (raw["completed"] = true) or IsVodCompleted(posSec, dur)
    if doneFlag
        if not keepCompleted then return invalid
        doneEntry = {}
        doneEntry["positionSec"] = 0
        doneEntry["durationSec"] = dur
        doneEntry["updatedAt"] = upd
        doneEntry["completed"] = true
        return doneEntry
    end if
    if posSec < 10 then return invalid
    entry = {}
    entry["positionSec"] = posSec
    entry["durationSec"] = dur
    title = Left(Text(raw["title"]).Trim(), 140)
    if title <> "" then entry["title"] = title
    posterVal = raw["posterUrl"]
    if posterVal = invalid then posterVal = raw["poster_url"]
    poster = Left(Text(posterVal).Trim(), 500)
    if poster <> "" then entry["posterUrl"] = poster
    entry["updatedAt"] = upd
    return entry
end function

function BoundVodProgress(progress as Dynamic, maxItems = 40 as Integer) as Object
    if maxItems <= 0 then maxItems = 40
    result = {}
    if type(progress) <> "roAssociativeArray" then return result
    pairs = []
    for each rawKey in progress
        movieId = CleanVodMovieId(rawKey)
        if movieId <> ""
            entry = SanitizeVodEntry(progress[rawKey], false)
            if entry <> invalid
                pairs.Push({ id: movieId, entry: entry, updatedAt: ToDouble(entry["updatedAt"]) })
            end if
        end if
    end for
    ' Insertion sort descending by updatedAt
    for i = 1 to pairs.Count() - 1
        cur = pairs[i]
        j = i - 1
        while j >= 0 and pairs[j].updatedAt < cur.updatedAt
            pairs[j + 1] = pairs[j]
            j--
        end while
        pairs[j + 1] = cur
    end for
    limit = pairs.Count() - 1
    if limit >= maxItems then limit = maxItems - 1
    for i = 0 to limit
        result[pairs[i].id] = pairs[i].entry
    end for
    return result
end function

function ParseVodProgress(raw as Dynamic) as Object
    if type(raw) = "roAssociativeArray" then return BoundVodProgress(raw, 40)
    source = Text(raw).Trim()
    if source = "" or Left(source, 1) <> "{" then return {}
    parsed = ParseJson(source)
    if type(parsed) <> "roAssociativeArray" then return {}
    return BoundVodProgress(parsed, 40)
end function

function SerializeVodProgress(progress as Dynamic, maxItems = 40 as Integer) as String
    return FormatJson(BoundVodProgress(progress, maxItems))
end function

function MergeVodProgress(localMap as Dynamic, cloudMap as Dynamic, maxItems = 40 as Integer) as Object
    merged = {}
    if type(localMap) = "roAssociativeArray"
        for each rawKey in localMap
            movieId = CleanVodMovieId(rawKey)
            if movieId <> ""
                entry = SanitizeVodEntry(localMap[rawKey], false)
                if entry <> invalid then merged[movieId] = entry
            end if
        end for
    end if
    if type(cloudMap) = "roAssociativeArray"
        for each rawKey in cloudMap
            movieId = CleanVodMovieId(rawKey)
            if movieId <> ""
                cloudEntry = SanitizeVodEntry(cloudMap[rawKey], true)
                if cloudEntry <> invalid
                    prev = invalid
                    if merged.DoesExist(movieId) then prev = merged[movieId]
                    if prev = invalid or ToDouble(cloudEntry["updatedAt"]) >= ToDouble(prev["updatedAt"])
                        if cloudEntry["completed"] = true
                            merged.Delete(movieId)
                        else
                            merged[movieId] = cloudEntry
                        end if
                    end if
                end if
            end if
        end for
    end if
    return BoundVodProgress(merged, maxItems)
end function

function UpdateLocalVodProgress(progressMap as Dynamic, movie as Dynamic, positionSec as Integer, durationSec as Integer, nowMs as Double, forceCompleted = false as Boolean) as Object
    updated = BoundVodProgress(progressMap, 40)
    movieId = MovieIdFromChannel(movie)
    if movieId = ""
        return { map: updated, changed: false, completed: false, movieId: "", payloadJson: "" }
    end if
    if positionSec < 0 then positionSec = 0
    if durationSec < 0 then durationSec = 0
    completed = forceCompleted or IsVodCompleted(positionSec, durationSec)
    if completed
        updated.Delete(movieId)
        entry = {}
        entry["positionSec"] = 0
        entry["durationSec"] = durationSec
        entry["updatedAt"] = nowMs
        entry["completed"] = true
        vodPatch = {}
        vodPatch[movieId] = entry
        payload = {}
        payload["vodProgress"] = vodPatch
        return { map: updated, changed: true, completed: true, movieId: movieId, payloadJson: FormatJson(payload) }
    end if
    if positionSec < 10
        return { map: updated, changed: false, completed: false, movieId: movieId, payloadJson: "" }
    end if
    entry = {}
    entry["positionSec"] = positionSec
    entry["durationSec"] = durationSec
    title = Left(Text(movie.title).Trim(), 140)
    if title <> "" then entry["title"] = title
    poster = Left(Text(movie.logo).Trim(), 500)
    if poster <> "" then entry["posterUrl"] = poster
    entry["updatedAt"] = nowMs
    updated[movieId] = entry
    updated = BoundVodProgress(updated, 40)
    vodPatch = {}
    vodPatch[movieId] = entry
    payload = {}
    payload["vodProgress"] = vodPatch
    return { map: updated, changed: true, completed: false, movieId: movieId, payloadJson: FormatJson(payload) }
end function

function VodResumePosition(progressMap as Dynamic, movie as Dynamic) as Integer
    if type(progressMap) <> "roAssociativeArray" or type(movie) <> "roAssociativeArray" then return 0
    movieId = MovieIdFromChannel(movie)
    if movieId = "" then return 0
    entry = invalid
    if progressMap.DoesExist(movieId)
        entry = progressMap[movieId]
    else
        lowerTarget = LCase(movieId)
        for each k in progressMap
            if LCase(CleanVodMovieId(k)) = lowerTarget
                entry = progressMap[k]
                exit for
            end if
        end for
    end if
    if type(entry) <> "roAssociativeArray" then return 0
    if entry["completed"] = true then return 0
    posSec = ToIntSafe(entry["positionSec"])
    dur = ToIntSafe(entry["durationSec"])
    if posSec < 10 or IsVodCompleted(posSec, dur) then return 0
    return posSec
end function

function MovieResumePrefix(progressMap as Dynamic, movie as Dynamic) as String
    posSec = VodResumePosition(progressMap, movie)
    if posSec < 10 then return ""
    return "Resume " + FormatResumeTime(posSec) + " · "
end function

function SanitizeReminders(raw as Dynamic) as Object
    result = []
    if type(raw) <> "roArray" then return result
    seen = {}
    for each item in raw
        if result.Count() >= 80 then exit for
        if type(item) = "roAssociativeArray"
            prog = Left(Text(item["programTitle"], Text(item["program_title"])).Trim(), 180)
            chKey = LCase(Text(item["channelKey"], Text(item["channel_key"])).Trim())
            chTitle = Left(Text(item["channelTitle"], Text(item["channel_title"])).Trim(), 120)
            chNum = Left(Text(item["channelNum"], Text(item["channel_num"])).Trim(), 24)
            startMs = ToDouble(item["startMs"])
            if startMs <= 0.0# then startMs = ToDouble(item["start_ms"])
            stopMs = ToDouble(item["stopMs"])
            if stopMs <= 0.0# then stopMs = ToDouble(item["stop_ms"])
            if prog <> "" and startMs > 0.0#
                id = Text(item["id"]).Trim()
                if id = "" then id = chKey + ":" + Str(startMs).Trim()
                if id <> "" and not seen.DoesExist(id)
                    seen[id] = true
                    if stopMs <= startMs then stopMs = startMs + 1800000.0#
                    result.Push({
                        id: id
                        channelKey: chKey
                        channelTitle: chTitle
                        channelNum: chNum
                        programTitle: prog
                        startMs: startMs
                        stopMs: stopMs
                    })
                end if
            end if
        end if
    end for
    return result
end function

function FindDueReminders(reminders as Dynamic, firedIds as Dynamic, nowMs as Double) as Object
    due = []
    if type(reminders) <> "roArray" or nowMs <= 0.0# then return due
    for each r in reminders
        if type(r) = "roAssociativeArray"
            id = Text(r.id).Trim()
            alreadyFired = (type(firedIds) = "roAssociativeArray" and id <> "" and firedIds.DoesExist(id))
            if id <> "" and not alreadyFired
                startMs = ToDouble(r.startMs)
                if startMs > 0.0# and nowMs >= (startMs - 60000.0#) and nowMs <= (startMs + 120000.0#)
                    due.Push(r)
                end if
            end if
        end if
    end for
    return due
end function

function FormatReminderToast(reminder as Dynamic) as String
    if type(reminder) <> "roAssociativeArray" then return ""
    prog = Text(reminder.programTitle, "Show").Trim()
    ch = Text(reminder.channelTitle).Trim()
    if ch <> "" then return "Starting Now: " + prog + " on " + ch
    return "Starting Now: " + prog
end function

' Continuous Live Playback layout helpers
function ResolveVideoLayout(playerMode as Dynamic, isMovie = false as Boolean, screenWidth = 1280 as Integer, screenHeight = 720 as Integer) as Object
    mode = LCase(Text(playerMode).Trim())
    if screenWidth <= 0 then screenWidth = 1280
    if screenHeight <= 0 then screenHeight = 720
    if mode = "fullscreen"
        return {
            visible: true
            x: 0
            y: 0
            width: screenWidth
            height: screenHeight
            scrimOpacity: 0.0
            showPipBadge: false
        }
    end if
    if isMovie = true
        return {
            visible: false
            x: 0
            y: 0
            width: 0
            height: 0
            scrimOpacity: 0.0
            showPipBadge: false
        }
    end if
    if mode = "guide_backdrop"
        return {
            visible: true
            x: 0
            y: 0
            width: screenWidth
            height: screenHeight
            scrimOpacity: 0.72
            showPipBadge: false
        }
    end if
    if mode = "pip"
        if screenWidth = 1280 and screenHeight = 720
            return {
                visible: true
                x: 960
                y: 500
                width: 284
                height: 160
                scrimOpacity: 0.0
                showPipBadge: true
            }
        end if
        pipW = Int(screenWidth * 424.0 / 1920.0 + 0.5)
        pipH = Int(screenHeight * 238.0 / 1080.0 + 0.5)
        pipX = Int(screenWidth * 1448.0 / 1920.0 + 0.5)
        pipY = Int(screenHeight * 768.0 / 1080.0 + 0.5)
        return {
            visible: true
            x: pipX
            y: pipY
            width: pipW
            height: pipH
            scrimOpacity: 0.0
            showPipBadge: true
        }
    end if
    return {
        visible: false
        x: 0
        y: 0
        width: 0
        height: 0
        scrimOpacity: 0.0
        showPipBadge: false
    }
end function

function ResolveBrowsePlayerMode(view as Dynamic, hasLiveChannel as Boolean) as String
    if not hasLiveChannel then return "off"
    v = LCase(Text(view).Trim())
    if v = "guide" or v = "schedule" then return "guide_backdrop"
    return "pip"
end function

' Movies & TV Series parsing and catalog grouping helpers
function CleanSeriesFragment(raw as String, trimLeading as Boolean, trimTrailing as Boolean) as String
    s = raw.Trim()
    if s = "" then return ""
    if trimLeading
        while Len(s) > 0
            ch = Left(s, 1)
            if ch = "-" or ch = ":" or ch = "|" or ch = "." or ch = "," or ch = " " or ch = "_" or ch = "·"
                s = Mid(s, 2).Trim()
            else
                exit while
            end if
        end while
    end if
    if trimTrailing
        while Len(s) > 0
            ch = Right(s, 1)
            if ch = "-" or ch = ":" or ch = "|" or ch = "." or ch = "," or ch = " " or ch = "_" or ch = "(" or ch = "[" or ch = "·"
                s = Left(s, Len(s) - 1).Trim()
            else
                exit while
            end if
        end while
    end if
    return s
end function

function ParseSeriesMetadata(title as Dynamic) as Object
    empty = { isSeries: false, seriesTitle: "", seasonNumber: 0, episodeNumber: 0, episodeTitle: "" }
    raw = Text(title).Trim()
    if raw = "" then return empty
    patterns = [
        "^(.*?)\bS(\d{1,2})\s*E(\d{1,3})\b(.*)$"
        "^(.*?)\bSeason\s*(\d{1,2})[\s,\-:]*Ep(?:isode)?\.?\s*(\d{1,3})\b(.*)$"
        "^(.*?)\b(\d{1,2})x(\d{2,3})\b(.*)$"
    ]
    for each pat in patterns
        re = CreateObject("roRegex", pat, "i")
        mArr = re.Match(raw)
        if type(mArr) = "roArray" and mArr.Count() >= 4
            sPart = CleanSeriesFragment(Text(mArr[1]), false, true)
            seasonNum = Int(Val(Text(mArr[2])))
            epNum = Int(Val(Text(mArr[3])))
            epPart = ""
            if mArr.Count() >= 5 then epPart = CleanSeriesFragment(Text(mArr[4]), true, false)
            if sPart <> "" and seasonNum > 0 and epNum > 0
                if Instr(1, sPart, " ") = 0
                    if Instr(1, sPart, ".") > 0 then sPart = sPart.Replace(".", " ").Trim()
                    if Instr(1, sPart, "_") > 0 then sPart = sPart.Replace("_", " ").Trim()
                end if
                return {
                    isSeries: true
                    seriesTitle: sPart
                    seasonNumber: seasonNum
                    episodeNumber: epNum
                    episodeTitle: epPart
                }
            end if
        end if
    end for
    return empty
end function

function FormatEpisodeCode(seasonNumber as Integer, episodeNumber as Integer) as String
    if seasonNumber > 0 and episodeNumber > 0
        return "S" + seasonNumber.ToStr() + "E" + episodeNumber.ToStr()
    else if episodeNumber > 0
        return "E" + episodeNumber.ToStr()
    end if
    return ""
end function

function FormatSeriesCountLabel(seasonCount as Integer, episodeCount as Integer) as String
    sCount = seasonCount
    if sCount <= 0 then sCount = 1
    eCount = episodeCount
    if eCount < 0 then eCount = 0
    sWord = "Seasons"
    if sCount = 1 then sWord = "Season"
    eWord = "Episodes"
    if eCount = 1 then eWord = "Episode"
    return sCount.ToStr() + " " + sWord + " · " + eCount.ToStr() + " " + eWord
end function

function FormatEpisodeResumeHint(vodProgress as Dynamic, ep as Dynamic) as String
    if type(ep) <> "roAssociativeArray" then return ""
    sNum = 0
    if ep.seasonNumber <> invalid and (type(ep.seasonNumber) = "Integer" or type(ep.seasonNumber) = "roInt") then sNum = ep.seasonNumber
    epNum = 0
    if ep.episodeNumber <> invalid and (type(ep.episodeNumber) = "Integer" or type(ep.episodeNumber) = "roInt") then epNum = ep.episodeNumber
    code = FormatEpisodeCode(sNum, epNum)
    posSec = VodResumePosition(vodProgress, ep)
    if posSec >= 10
        if code <> "" then return "Resume " + FormatResumeTime(posSec) + " · " + code
        return "Resume " + FormatResumeTime(posSec)
    end if
    parts = []
    if code <> "" then parts.Push(code)
    if ep.runtimeMinutes <> invalid and (type(ep.runtimeMinutes) = "Integer" or type(ep.runtimeMinutes) = "roInt") and ep.runtimeMinutes > 0
        parts.Push(ep.runtimeMinutes.ToStr() + " min")
    end if
    if parts.Count() > 0 then return parts.Join(" · ")
    return Text(ep.group, "Episode")
end function

function VodUpdatedAtForMovie(vodProgress as Dynamic, movie as Dynamic) as Double
    if type(vodProgress) <> "roAssociativeArray" or type(movie) <> "roAssociativeArray" then return 0.0#
    movieId = MovieIdFromChannel(movie)
    if movieId = "" then return 0.0#
    if vodProgress.DoesExist(movieId) and type(vodProgress[movieId]) = "roAssociativeArray"
        return ToDouble(vodProgress[movieId]["updatedAt"])
    end if
    lowerTarget = LCase(movieId)
    for each k in vodProgress
        if LCase(CleanVodMovieId(k)) = lowerTarget and type(vodProgress[k]) = "roAssociativeArray"
            return ToDouble(vodProgress[k]["updatedAt"])
        end if
    end for
    return 0.0#
end function

function SortEpisodesAscending(episodes as Object) as Object
    sorted = []
    if type(episodes) <> "roArray" then return sorted
    for each ep in episodes
        sorted.Push(ep)
    end for
    for i = 1 to sorted.Count() - 1
        cur = sorted[i]
        curS = 0
        if cur.seasonNumber <> invalid then curS = cur.seasonNumber
        curE = 0
        if cur.episodeNumber <> invalid then curE = cur.episodeNumber
        curT = LCase(Text(cur.title))
        j = i - 1
        while j >= 0
            prev = sorted[j]
            prevS = 0
            if prev.seasonNumber <> invalid then prevS = prev.seasonNumber
            prevE = 0
            if prev.episodeNumber <> invalid then prevE = prev.episodeNumber
            prevT = LCase(Text(prev.title))
            swap = false
            if prevS > curS
                swap = true
            else if prevS = curS and prevE > curE
                swap = true
            else if prevS = curS and prevE = curE and prevT > curT
                swap = true
            end if
            if not swap then exit while
            sorted[j + 1] = sorted[j]
            j--
        end while
        sorted[j + 1] = cur
    end for
    return sorted
end function

function GroupMoviesCatalog(movies as Dynamic, vodProgress = {} as Dynamic) as Object
    emptyRes = { sections: [], allItems: [], series: [], continueWatching: [], genres: [] }
    if type(movies) <> "roArray" or movies.Count() = 0 then return emptyRes

    cwPairs = []
    seriesOrder = []
    seriesMap = {}
    standalone = []

    for each mv in movies
        if type(mv) = "roAssociativeArray"
            if VodResumePosition(vodProgress, mv) >= 10
                cwPairs.Push({ item: mv, updatedAt: VodUpdatedAtForMovie(vodProgress, mv) })
            end if
            sTitle = Text(mv.seriesTitle).Trim()
            if sTitle = ""
                parsed = ParseSeriesMetadata(Text(mv.title))
                if parsed.isSeries then sTitle = parsed.seriesTitle
            end if
            if sTitle <> ""
                sKey = LCase(sTitle)
                if not seriesMap.DoesExist(sKey)
                    seriesMap[sKey] = { title: sTitle, episodes: [] }
                    seriesOrder.Push(sKey)
                end if
                seriesMap[sKey].episodes.Push(mv)
            else
                standalone.Push(mv)
            end if
        end if
    end for

    ' Sort Continue Watching descending by updatedAt
    for i = 1 to cwPairs.Count() - 1
        cur = cwPairs[i]
        j = i - 1
        while j >= 0 and cwPairs[j].updatedAt < cur.updatedAt
            cwPairs[j + 1] = cwPairs[j]
            j--
        end while
        cwPairs[j + 1] = cur
    end for
    cwItems = []
    for each pair in cwPairs
        cwItems.Push(pair.item)
    end for

    ' Build grouped Series cards
    seriesCards = []
    for each sKey in seriesOrder
        bucket = seriesMap[sKey]
        eps = SortEpisodesAscending(bucket.episodes)
        seasonsSeen = {}
        genresSeen = {}
        genresArr = []
        bestLogo = ""
        bestBackdrop = ""
        bestDesc = ""
        bestYear = 0
        for each ep in eps
            sn = 1
            if ep.seasonNumber <> invalid and (type(ep.seasonNumber) = "Integer" or type(ep.seasonNumber) = "roInt") and ep.seasonNumber > 0
                sn = ep.seasonNumber
            end if
            seasonsSeen[sn.ToStr()] = true
            if bestLogo = "" and IsWebUrl(Text(ep.logo)) then bestLogo = Text(ep.logo)
            if bestBackdrop = "" and IsWebUrl(Text(ep.backdropUrl)) then bestBackdrop = Text(ep.backdropUrl)
            if bestDesc = "" and Text(ep.description).Trim() <> "" then bestDesc = Text(ep.description).Trim()
            if ep.releaseYear <> invalid and (type(ep.releaseYear) = "Integer" or type(ep.releaseYear) = "roInt") and ep.releaseYear > bestYear
                bestYear = ep.releaseYear
            end if
            if type(ep.genres) = "roArray"
                for each g in ep.genres
                    gClean = Text(g).Trim()
                    gLow = LCase(gClean)
                    if gClean <> "" and not genresSeen.DoesExist(gLow)
                        genresSeen[gLow] = true
                        genresArr.Push(gClean)
                    end if
                end for
            end if
        end for
        sCount = seasonsSeen.Count()
        if sCount <= 0 then sCount = 1
        eCount = eps.Count()
        countLabel = FormatSeriesCountLabel(sCount, eCount)
        gLabel = MovieGenresLabel(genresArr)
        groupLine = countLabel
        if gLabel <> "" then groupLine += " · " + gLabel
        seriesCards.Push({
            id: "series:" + sKey
            isSeriesGroup: true
            isMovie: false
            title: bucket.title
            seriesTitle: bucket.title
            number: "SERIES"
            logo: bestLogo
            backdropUrl: bestBackdrop
            releaseYear: bestYear
            runtimeMinutes: 0
            genres: genresArr
            countLabel: countLabel
            group: groupLine
            description: bestDesc
            seasonCount: sCount
            episodeCount: eCount
            episodes: eps
        })
    end for

    ' Top-level catalog items (standalone movies + grouped series cards)
    allTop = []
    for each mv in standalone
        allTop.Push(mv)
    end for
    for each sc in seriesCards
        allTop.Push(sc)
    end for

    ' Build categorized sections
    sections = []
    if cwItems.Count() > 0
        sections.Push({ id: "continue", title: "Continue Watching", items: cwItems })
    end if
    if allTop.Count() > 0
        sections.Push({ id: "recent", title: "Recently Added", items: allTop })
    end if
    if seriesCards.Count() > 0
        sections.Push({ id: "series", title: "TV Series", items: seriesCards })
    end if

    ' Build Genre sections across standalone movies & grouped series
    genreItems = {}
    genreDisplay = {}
    genreKeys = []
    for each entry in allTop
        if type(entry.genres) = "roArray"
            for each g in entry.genres
                gClean = Text(g).Trim()
                gLow = LCase(gClean)
                if gClean <> ""
                    if not genreItems.DoesExist(gLow)
                        genreItems[gLow] = []
                        genreDisplay[gLow] = gClean
                        genreKeys.Push(gLow)
                    end if
                    genreItems[gLow].Push(entry)
                end if
            end for
        end if
    end for
    ' Sort genre keys alphabetically
    for i = 1 to genreKeys.Count() - 1
        cur = genreKeys[i]
        j = i - 1
        while j >= 0 and genreKeys[j] > cur
            genreKeys[j + 1] = genreKeys[j]
            j--
        end while
        genreKeys[j + 1] = cur
    end for
    genreNames = []
    for each gLow in genreKeys
        gTitle = genreDisplay[gLow]
        genreNames.Push(gTitle)
        sections.Push({ id: "genre:" + gLow, title: gTitle, items: genreItems[gLow] })
    end for

    return {
        sections: sections
        allItems: allTop
        series: seriesCards
        continueWatching: cwItems
        genres: genreNames
    }
end function

' Color-Coded EPG category, accent hex, and badge helpers
function ClassifyEpgCategoryText(rawUpper as String) as String
    if rawUpper = "" then return ""
    for each kw in ["SPORT", "FOOTBALL", "BASKETBALL", "BASEBALL", "HOCKEY", "SOCCER", "TENNIS", "GOLF", "BOXING", "UFC", "MMA", "WRESTL", "RACING", "NASCAR", "NBA", "NFL", "MLB", "NHL", "NCAA", "ESPN", "PPV", "ATHLET", "DEPORT"]
        if Instr(1, rawUpper, kw) > 0 then return "SPORTS"
    end for
    for each kw in ["MOVIE", "FILM", "CINEMA", "FEATURE", "THRILLER", "HORROR", "SCI-FI", "ACTION", "ROMANCE", "WESTERN", "HBO", "SHOWTIME", "STARZ", "CINEMAX", "PELICULA"]
        if Instr(1, rawUpper, kw) > 0 then return "MOVIES"
    end for
    for each kw in ["NEWS", "WEATHER", "FINANC", "BUSINESS", "POLITIC", "CURRENT AFFAIRS", "DOCUMENTARY", "CNN", "MSNBC", "CNBC", "BLOOMBERG", "NOTICIA", "INFO"]
        if Instr(1, rawUpper, kw) > 0 then return "NEWS"
    end for
    for each kw in ["KID", "CHILD", "CARTOON", "ANIMAT", "FAMILY", "DISNEY", "NICK", "JUNIOR", "TOON", "INFANTIL", "TEEN"]
        if Instr(1, rawUpper, kw) > 0 then return "KIDS"
    end for
    for each kw in ["ENTERTAIN", "COMEDY", "DRAMA", "SERIES", "SHOW", "REALITY", "MUSIC", "VARIETY", "TALK", "LIFESTYLE", "COOK", "FOOD", "TRAVEL", "SITCOM", "SOAP", "NOVELA", "CRIME", "MYSTERY"]
        if Instr(1, rawUpper, kw) > 0 then return "ENTERTAINMENT"
    end for
    return ""
end function

function EpgCategoryBucket(category as Dynamic, channelGroup = "" as Dynamic) as String
    catUpper = UCase(Text(category).Trim())
    hit = ClassifyEpgCategoryText(catUpper)
    if hit <> "" then return hit
    grpUpper = UCase(Text(channelGroup).Trim())
    hit = ClassifyEpgCategoryText(grpUpper)
    if hit <> "" then return hit
    return "GENERAL"
end function

function EpgCategoryAccentHex(bucket as Dynamic) as String
    b = UCase(Text(bucket).Trim())
    if b = "SPORTS" then return "#10B981"
    if b = "MOVIES" then return "#F59E0B"
    if b = "NEWS" then return "#EF4444"
    if b = "KIDS" then return "#A855F7"
    if b = "ENTERTAINMENT" then return "#38BDF8"
    return "#64748B"
end function

function FormatEpgBadges(programme as Dynamic, channel = invalid as Dynamic) as Object
    progCat = ""
    isLive = false
    isNew = false
    quality = ""
    if type(programme) = "roAssociativeArray"
        progCat = Text(programme.category).Trim()
        if programme.isLive = true then isLive = true
        if programme.isNew = true then isNew = true
        rawQ = UCase(Text(programme.quality).Trim())
        if rawQ = "UHD" or rawQ = "4K" or Instr(1, rawQ, "4K") > 0 or Instr(1, rawQ, "UHD") > 0
            quality = "4K"
        else if rawQ = "HD" or rawQ = "FHD" or rawQ = "1080P" or rawQ = "720P" or Instr(1, rawQ, "HD") > 0
            quality = "HD"
        else if rawQ <> ""
            quality = rawQ
        end if
    end if
    chGroup = ""
    if type(channel) = "roAssociativeArray"
        chGroup = Text(channel.group).Trim()
        if Text(channel.eventTitle).Trim() <> "" then isLive = true
        if quality = ""
            chTitleUp = UCase(Text(channel.title))
            if SportsWordContains(chTitleUp, "4K") or SportsWordContains(chTitleUp, "UHD")
                quality = "4K"
            else if SportsWordContains(chTitleUp, "FHD") or SportsWordContains(chTitleUp, "HD")
                quality = "HD"
            end if
        end if
    end if
    bucket = EpgCategoryBucket(progCat, chGroup)
    accentHex = EpgCategoryAccentHex(bucket)
    catLabel = ""
    if progCat <> ""
        catLabel = Left(UCase(progCat), 18)
    else if bucket <> "GENERAL"
        catLabel = bucket
    end if
    badges = []
    seen = {}
    if isLive
        badges.Push("LIVE") : seen["LIVE"] = true
    end if
    if isNew and not seen.DoesExist("NEW")
        badges.Push("NEW") : seen["NEW"] = true
    end if
    if quality <> "" and not seen.DoesExist(quality)
        badges.Push(quality) : seen[quality] = true
    end if
    if catLabel <> "" and not seen.DoesExist(catLabel)
        badges.Push(catLabel) : seen[catLabel] = true
    end if
    return {
        badges: badges
        text: badges.Join(" · ")
        isLive: isLive
        isNew: isNew
        quality: quality
        category: catLabel
        bucket: bucket
        accentHex: accentHex
    }
end function

