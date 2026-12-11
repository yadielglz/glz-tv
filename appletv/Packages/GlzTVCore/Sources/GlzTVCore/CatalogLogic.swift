import Foundation

// MARK: - Continuous Live Presentation

public func resolveLivePresentation(
    playerFullscreen: Bool,
    liveStreamActive: Bool,
    activeTab: AppTab
) -> LivePresentationMode {
    if playerFullscreen { return .fullscreen }
    guard liveStreamActive else { return .hidden }
    return activeTab == .guide ? .guideBackdrop : .pip
}

// MARK: - EPG Color-Coding & Badges

public enum EpgCategoryBucket: String, CaseIterable, Sendable {
    case sports
    case movies
    case news
    case kids
    case entertainment
    case general

    public var accentHex: String {
        switch self {
        case .sports: return "#10B981"
        case .movies: return "#F59E0B"
        case .news: return "#EF4444"
        case .kids: return "#A855F7"
        case .entertainment: return "#38BDF8"
        case .general: return "#64748B"
        }
    }
}

public struct EpgBadges: Equatable, Sendable {
    public let bucket: EpgCategoryBucket
    public let isLive: Bool
    public let isNew: Bool
    public let quality: String
    public let categoryLabel: String

    public init(bucket: EpgCategoryBucket, isLive: Bool, isNew: Bool, quality: String, categoryLabel: String) {
        self.bucket = bucket
        self.isLive = isLive
        self.isNew = isNew
        self.quality = quality
        self.categoryLabel = categoryLabel
    }
}

public func resolveEpgCategoryBucket(category: String?, channelGroup: String?) -> EpgCategoryBucket {
    let hay = "\(category ?? "") \(channelGroup ?? "")".lowercased()
    let patterns: [(EpgCategoryBucket, String)] = [
        (.sports, "\\b(sport|sports|nba|nfl|mlb|nhl|ncaa|soccer|football|baseball|basketball|boxing|ufc|mma|golf|tennis|racing|f1|espn|ppv|live event)\\b"),
        (.movies, "\\b(movie|movies|film|cinema|thriller|action|sci-fi|horror|feature|hbo|showtime|starz|cinemax)\\b"),
        (.news, "\\b(news|weather|business|politics|headline|cnn|msnbc|fox news|cnbc|bbc|noticias)\\b"),
        (.kids, "\\b(kid|kids|children|family|animation|cartoon|disney|nick|pbs kids|juvenil|infantil)\\b"),
        (.entertainment, "\\b(entertainment|comedy|drama|reality|talk|variety|music|documentary|lifestyle|series|sitcom|local|network)\\b")
    ]
    for (bucket, pattern) in patterns {
        if hay.range(of: pattern, options: .regularExpression) != nil {
            return bucket
        }
    }
    return .general
}

public func resolveEpgBadges(
    programme: Programme?,
    channel: Channel?,
    nowSeconds: Double = Date().timeIntervalSince1970
) -> EpgBadges {
    let bucket = resolveEpgCategoryBucket(category: programme?.category, channelGroup: channel?.group)
    let isAiring = programme?.isAiring(at: nowSeconds) ?? false
    let isLive = (programme?.isLive == true) || (channel?.isLiveEvent == true) || (isAiring && bucket == .sports)
    let isNew = programme?.isNew == true
    let rawQuality = (programme?.quality ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
    let hint = "\(channel?.title ?? "") \(programme?.title ?? "")"
    let quality: String
    if !rawQuality.isEmpty {
        quality = rawQuality
    } else if hint.range(of: "\\b(4k|uhd)\\b", options: [.regularExpression, .caseInsensitive]) != nil {
        quality = "4K"
    } else if hint.range(of: "\\b(hd|fhd|1080p|720p)\\b", options: [.regularExpression, .caseInsensitive]) != nil {
        quality = "HD"
    } else {
        quality = ""
    }
    let catText = [programme?.category, channel?.group, quality.isEmpty ? "TV" : quality]
        .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
        .first { !$0.isEmpty } ?? "TV"
    return EpgBadges(bucket: bucket, isLive: isLive, isNew: isNew, quality: quality, categoryLabel: catText)
}

// MARK: - Movies & TV Series Grouping

public struct SeriesMetadata: Equatable, Sendable {
    public let isEpisode: Bool
    public let seriesTitle: String
    public let season: Int
    public let episode: Int
    public let episodeTitle: String
}

public struct SeriesEpisode: Identifiable, Hashable, Sendable {
    public let movie: MovieItem
    public let season: Int
    public let episode: Int
    public let episodeTitle: String

    public var id: String { movie.id }
}

public struct TvSeriesGroup: Identifiable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let posterUrl: String?
    public let backdropUrl: String?
    public let description: String
    public let releaseYear: Int?
    public let genres: [String]
    public let episodesBySeason: [Int: [SeriesEpisode]]

    public var sortedSeasons: [Int] { episodesBySeason.keys.sorted() }
    public var seasonCount: Int { episodesBySeason.count }
    public var episodeCount: Int { episodesBySeason.values.reduce(0) { $0 + $1.count } }
}

public struct MovieGenreRail: Identifiable, Hashable, Sendable {
    public let genre: String
    public let items: [MovieItem]
    public var id: String { genre }
}

public struct MoviesCatalog: Sendable {
    public let featured: MovieItem?
    public let continueWatching: [MovieItem]
    public let recentlyAdded: [MovieItem]
    public let standalone: [MovieItem]
    public let series: [TvSeriesGroup]
    public let genreRails: [MovieGenreRail]
    public let filterTabs: [String]
}

public func parseSeriesMetadata(movie: MovieItem) -> SeriesMetadata {
    let title = movie.title.trimmingCharacters(in: .whitespacesAndNewlines)
    if let explicit = movie.seriesTitle?.trimmingCharacters(in: .whitespacesAndNewlines), !explicit.isEmpty {
        return SeriesMetadata(
            isEpisode: true,
            seriesTitle: explicit,
            season: max(1, movie.seasonNumber ?? 1),
            episode: max(1, movie.episodeNumber ?? 1),
            episodeTitle: title
        )
    }

    let sxePattern = "^(.+?)\\s*[-–:|]?\\s*S(\\d{1,2})\\s*E(\\d{1,3})(?:\\s*[-–:|]\\s*(.*))?$"
    if let match = firstRegexMatch(sxePattern, in: title) {
        let series = match[1].trimmingCharacters(in: .whitespacesAndNewlines)
        let season = max(1, Int(match[2]) ?? 1)
        let episode = max(1, Int(match[3]) ?? 1)
        let epTitle = match.count > 4 ? match[4].trimmingCharacters(in: .whitespacesAndNewlines) : ""
        return SeriesMetadata(
            isEpisode: true,
            seriesTitle: series,
            season: season,
            episode: episode,
            episodeTitle: epTitle.isEmpty ? "Episode \(episode)" : epTitle
        )
    }

    let verbosePattern = "^(.+?)\\s*[-–:|]?\\s*Season\\s+(\\d{1,2})\\s*(?:Episode|Ep\\.?)\\s+(\\d{1,3})(?:\\s*[-–:|]\\s*(.*))?$"
    if let match = firstRegexMatch(verbosePattern, in: title) {
        let series = match[1].trimmingCharacters(in: .whitespacesAndNewlines)
        let season = max(1, Int(match[2]) ?? 1)
        let episode = max(1, Int(match[3]) ?? 1)
        let epTitle = match.count > 4 ? match[4].trimmingCharacters(in: .whitespacesAndNewlines) : ""
        return SeriesMetadata(
            isEpisode: true,
            seriesTitle: series,
            season: season,
            episode: episode,
            episodeTitle: epTitle.isEmpty ? "Episode \(episode)" : epTitle
        )
    }

    return SeriesMetadata(isEpisode: false, seriesTitle: "", season: 0, episode: 0, episodeTitle: title)
}

public func groupMoviesCatalog(
    movies: [MovieItem],
    vodProgress: [String: VodProgressEntry]
) -> MoviesCatalog {
    var seriesBuckets: [String: (title: String, poster: String?, backdrop: String?, desc: String, year: Int?, genres: [String], eps: [SeriesEpisode])] = [:]
    var standalone: [MovieItem] = []

    for movie in movies {
        let meta = parseSeriesMetadata(movie: movie)
        if meta.isEpisode && !meta.seriesTitle.isEmpty {
            let key = meta.seriesTitle.lowercased()
            let ep = SeriesEpisode(movie: movie, season: meta.season, episode: meta.episode, episodeTitle: meta.episodeTitle)
            if var existing = seriesBuckets[key] {
                if existing.poster == nil { existing.poster = movie.posterUrl }
                if existing.backdrop == nil { existing.backdrop = movie.backdropUrl }
                if existing.desc.isEmpty { existing.desc = movie.description ?? "" }
                existing.eps.append(ep)
                seriesBuckets[key] = existing
            } else {
                seriesBuckets[key] = (
                    title: meta.seriesTitle,
                    poster: movie.posterUrl,
                    backdrop: movie.backdropUrl,
                    desc: movie.description ?? "",
                    year: movie.releaseYear,
                    genres: movie.genres ?? [],
                    eps: [ep]
                )
            }
        } else {
            standalone.append(movie)
        }
    }

    let seriesGroups: [TvSeriesGroup] = seriesBuckets.values.map { bucket in
        var bySeason: [Int: [SeriesEpisode]] = [:]
        for ep in bucket.eps.sorted(by: { $0.season == $1.season ? $0.episode < $1.episode : $0.season < $1.season }) {
            bySeason[ep.season, default: []].append(ep)
        }
        let slug = bucket.title.lowercased().replacingOccurrences(of: "[^a-z0-9]+", with: "-", options: .regularExpression)
        return TvSeriesGroup(
            id: "series:\(slug)",
            title: bucket.title,
            posterUrl: bucket.poster,
            backdropUrl: bucket.backdrop,
            description: bucket.desc,
            releaseYear: bucket.year,
            genres: bucket.genres,
            episodesBySeason: bySeason
        )
    }.sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }

    let continueWatching = movies.compactMap { movie -> (MovieItem, Int64)? in
        guard let prog = vodProgress[movie.id], prog.completed != true, prog.positionSec >= 10 else { return nil }
        return (movie, prog.updatedAt)
    }
    .sorted { $0.1 > $1.1 }
    .map(\.0)

    let recentlyAdded = standalone.sorted { ($0.releaseYear ?? 0) > ($1.releaseYear ?? 0) }

    var genreOrder: [String] = []
    var genreMap: [String: [MovieItem]] = [:]
    for movie in standalone {
        for raw in movie.genres ?? [] {
            let g = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            if g.isEmpty { continue }
            if genreMap[g] == nil { genreOrder.append(g) }
            genreMap[g, default: []].append(movie)
        }
    }
    let genreRails = genreOrder.compactMap { g -> MovieGenreRail? in
        guard let items = genreMap[g], !items.isEmpty else { return nil }
        return MovieGenreRail(genre: g, items: items)
    }

    var filterTabs = ["ALL"]
    if !seriesGroups.isEmpty { filterTabs.append("SERIES") }
    filterTabs.append(contentsOf: genreOrder)

    let featured = continueWatching.first(where: { !($0.backdropUrl ?? "").isEmpty })
        ?? recentlyAdded.first(where: { !($0.backdropUrl ?? "").isEmpty })
        ?? continueWatching.first
        ?? recentlyAdded.first
        ?? movies.first

    return MoviesCatalog(
        featured: featured,
        continueWatching: continueWatching,
        recentlyAdded: recentlyAdded,
        standalone: standalone,
        series: seriesGroups,
        genreRails: genreRails,
        filterTabs: filterTabs
    )
}

// MARK: - Resume Time & Cloud Sync

public func formatResumeTime(seconds: Int) -> String {
    let clamped = max(0, seconds)
    let hrs = clamped / 3600
    let mins = (clamped % 3600) / 60
    let secs = clamped % 60
    if hrs > 0 {
        return String(format: "%d:%02d:%02d", hrs, mins, secs)
    }
    return String(format: "%d:%02d", mins, secs)
}

public func isVodCompleted(positionSec: Int, durationSec: Int) -> Bool {
    guard durationSec >= 60 else { return false }
    return Double(positionSec) / Double(durationSec) >= 0.94
}

public func mergeSyncStates(local: SubscriberSyncState, cloud: SubscriberSyncState) -> SubscriberSyncState {
    var seenFavs = Set<String>()
    var favs: [String] = []
    for raw in cloud.favorites + local.favorites {
        let key = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if key.isEmpty || seenFavs.contains(key) { continue }
        seenFavs.insert(key)
        favs.append(key)
    }

    var vod = cloud.vodProgress
    for (movieId, localEntry) in local.vodProgress {
        if let existing = vod[movieId], existing.updatedAt > localEntry.updatedAt {
            continue
        }
        vod[movieId] = localEntry
    }
    vod = vod.filter { _, entry in entry.completed != true && entry.positionSec >= 10 }

    var reminderMap: [String: ProgramReminder] = [:]
    for r in local.reminders + cloud.reminders {
        reminderMap[r.id] = r
    }
    let reminders = reminderMap.values.sorted { $0.startMs < $1.startMs }
    return SubscriberSyncState(favorites: favs, vodProgress: vod, reminders: reminders, updatedAt: cloud.updatedAt ?? local.updatedAt)
}

public func findDueReminders(
    reminders: [ProgramReminder],
    firedIds: Set<String>,
    nowMs: Int64
) -> [ProgramReminder] {
    reminders.filter { r in
        !firedIds.contains(r.id) && nowMs >= r.startMs - 60_000 && nowMs <= r.startMs + 120_000
    }
}

public func findDirectChannelForGame(game: SportsGame, channels: [Channel]) -> Channel? {
    let away = game.away.name.lowercased()
    let home = game.home.name.lowercased()
    if let eventMatch = channels.first(where: { ch in
        ch.isLiveEvent && (ch.title.lowercased().contains(away) || ch.title.lowercased().contains(home))
    }) {
        return eventMatch
    }
    let bc = game.broadcast.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    if !bc.isEmpty {
        let tokens = bc.split(separator: "/").map { $0.trimmingCharacters(in: .whitespaces) }
        for token in tokens where token.count >= 2 {
            if let match = channels.first(where: { $0.title.lowercased().contains(token) }) {
                return match
            }
        }
    }
    return nil
}

public func buildNormalizedSummaryLookup(from summaries: [String: GuideSummary]) -> [String: GuideSummary] {
    var out: [String: GuideSummary] = [:]
    for (rawKey, summary) in summaries {
        guard summary.now != nil || summary.next != nil else { continue }
        let lower = rawKey.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !lower.isEmpty, out[lower] == nil {
            out[lower] = summary
        }
        let norm = XMLTVParser.normalizeAlphaNum(rawKey)
        if !norm.isEmpty, out["norm:\(norm)"] == nil {
            out["norm:\(norm)"] = summary
        }
        let core = XMLTVParser.coreChannelName(rawKey)
        if core.count >= 2, out["core:\(core)"] == nil {
            out["core:\(core)"] = summary
        }
    }
    return out
}

public func resolveGuideSummary(
    for channel: Channel,
    summaries: [String: GuideSummary],
    normalizedLookup: [String: GuideSummary]? = nil
) -> GuideSummary? {
    for exact in [channel.id, channel.tvgId, channel.title] where !exact.isEmpty {
        if let hit = summaries[exact], hit.now != nil || hit.next != nil {
            return hit
        }
    }
    let lookup = normalizedLookup ?? buildNormalizedSummaryLookup(from: summaries)
    for raw in [channel.tvgId, channel.id, channel.title, channel.canonicalKey] where !raw.isEmpty {
        let lower = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let hit = lookup[lower] { return hit }
        let norm = XMLTVParser.normalizeAlphaNum(raw)
        if let hit = lookup["norm:\(norm)"] { return hit }
        let core = XMLTVParser.coreChannelName(raw)
        if core.count >= 2, let hit = lookup["core:\(core)"] { return hit }
    }
    return nil
}

private func firstRegexMatch(_ pattern: String, in text: String) -> [String]? {
    guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { return nil }
    let range = NSRange(text.startIndex..., in: text)
    guard let match = regex.firstMatch(in: text, range: range) else { return nil }
    var out: [String] = []
    for i in 0..<match.numberOfRanges {
        if let r = Range(match.range(at: i), in: text) {
            out.append(String(text[r]))
        } else {
            out.append("")
        }
    }
    return out
}

// MARK: - Horizontal EPG Timeline Projection

public func floorToHalfHour(_ epochSeconds: Double) -> Double {
    let slotSec: Double = 1800
    return floor(epochSeconds / slotSec) * slotSec
}

public func buildTimelineSlots(windowStart: Double, windowMinutes: Int = 180) -> [Double] {
    let slotCount = max(1, windowMinutes / 30)
    return (0..<slotCount).map { windowStart + Double($0) * 1800.0 }
}

public func projectChannelToTimeline(
    channel: Channel,
    programmes: [Programme],
    summary: GuideSummary?,
    windowStart: Double,
    windowMinutes: Int = 180,
    nowSeconds: Double = Date().timeIntervalSince1970
) -> [TimelineBlock] {
    let windowSec = Double(max(30, windowMinutes)) * 60.0
    let windowEnd = windowStart + windowSec

    // Merge full schedule + summary fallback so channels always render cleanly even before full XMLTV hydrates
    var sourceList = programmes
    if sourceList.isEmpty, let summary {
        if let n = summary.now { sourceList.append(n) }
        if let nx = summary.next { sourceList.append(nx) }
    }

    let overlapping = sourceList
        .filter { $0.end > windowStart && $0.start < windowEnd && $0.end > $0.start }
        .sorted { $0.start == $1.start ? $0.end < $1.end : $0.start < $1.start }

    guard !overlapping.isEmpty else {
        return [
            TimelineBlock(
                id: "\(channel.id):fallback:\(Int(windowStart))",
                channelId: channel.id,
                programme: nil,
                title: "\(channel.title) — Live Broadcast",
                start: windowStart,
                end: windowEnd,
                widthFraction: 1.0,
                isAiring: windowStart <= nowSeconds && windowEnd > nowSeconds,
                isFallback: true
            )
        ]
    }

    var blocks: [TimelineBlock] = []
    var cursor = windowStart

    for (idx, prog) in overlapping.enumerated() {
        let clampedStart = max(cursor, max(windowStart, prog.start))
        let clampedEnd = min(windowEnd, prog.end)
        if clampedEnd <= clampedStart { continue }

        // Fill meaningful gaps (> 2 min) with a subtle Live Broadcast filler so columns align to the time header
        if clampedStart - cursor >= 120 {
            let gapFrac = (clampedStart - cursor) / windowSec
            blocks.append(
                TimelineBlock(
                    id: "\(channel.id):gap:\(Int(cursor))",
                    channelId: channel.id,
                    programme: nil,
                    title: "Live Broadcast",
                    start: cursor,
                    end: clampedStart,
                    widthFraction: gapFrac,
                    isAiring: cursor <= nowSeconds && clampedStart > nowSeconds,
                    isFallback: true
                )
            )
        }

        let frac = (clampedEnd - clampedStart) / windowSec
        blocks.append(
            TimelineBlock(
                id: "\(channel.id):\(idx):\(Int(prog.start))",
                channelId: channel.id,
                programme: prog,
                title: prog.title,
                start: prog.start,
                end: prog.end,
                widthFraction: frac,
                isAiring: prog.start <= nowSeconds && prog.end > nowSeconds,
                isFallback: false
            )
        )
        cursor = clampedEnd
    }

    if windowEnd - cursor >= 120 {
        let tailFrac = (windowEnd - cursor) / windowSec
        blocks.append(
            TimelineBlock(
                id: "\(channel.id):tail:\(Int(cursor))",
                channelId: channel.id,
                programme: nil,
                title: "Live Programming",
                start: cursor,
                end: windowEnd,
                widthFraction: tailFrac,
                isAiring: cursor <= nowSeconds && windowEnd > nowSeconds,
                isFallback: true
            )
        )
    }

    return blocks
}

// MARK: - Remote Hub Sync, Launch Policy & Expanded Sports Filtering

public func shouldTriggerRemoteConfigSync(
    lastConfigVersion: Int?,
    heartbeat: HeartbeatResponse
) -> Bool {
    if (heartbeat.pendingCommandsCount ?? 0) > 0 {
        return true
    }
    if let remoteVer = heartbeat.configVersion, let localVer = lastConfigVersion, remoteVer != localVer {
        return true
    }
    return false
}

public func resolveStartTab(startDestination: String?) -> AppTab {
    switch (startDestination ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
    case "guide", "epg", "tv", "live": return .guide
    case "movies", "vod": return .movies
    case "sports": return .sports
    case "radio": return .radio
    case "weather": return .weather
    case "settings": return .settings
    default: return .home
    }
}

public func matchesSportsFilter(game: SportsGame, filter: String) -> Bool {
    switch filter.uppercased() {
    case "ALL": return true
    case "LIVE": return game.isLive
    case "NCAA": return game.league == "NCAAF" || game.league == "NCAAB" || game.league == "NCAA"
    case "SOCCER": return game.league == "MLS" || game.league == "EPL" || game.league == "UCL" || game.league == "SOCCER"
    default: return game.league.uppercased() == filter.uppercased()
    }
}

public func formatSleepCountdown(remainingSeconds: Int) -> String {
    let clamped = max(0, remainingSeconds)
    let mins = clamped / 60
    let secs = clamped % 60
    if mins >= 60 {
        return String(format: "%dh %02dm", mins / 60, mins % 60)
    }
    return String(format: "%d:%02d", mins, secs)
}
