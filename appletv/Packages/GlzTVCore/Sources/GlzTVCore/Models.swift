import Foundation

// MARK: - Navigation & Playback Modes

public enum AppTab: String, CaseIterable, Identifiable, Sendable {
    case home
    case guide
    case sports
    case movies
    case radio
    case weather
    case settings

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .home: return "Home"
        case .guide: return "Guide"
        case .sports: return "Sports"
        case .movies: return "Movies"
        case .radio: return "Radio"
        case .weather: return "Weather"
        case .settings: return "Settings"
        }
    }

    public var systemImage: String {
        switch self {
        case .home: return "house.fill"
        case .guide: return "tv.fill"
        case .sports: return "sportscourt.fill"
        case .movies: return "film.fill"
        case .radio: return "radio.fill"
        case .weather: return "cloud.sun.fill"
        case .settings: return "gearshape.fill"
        }
    }
}

public enum LivePresentationMode: Equatable, Sendable {
    case hidden
    case fullscreen
    case guideBackdrop
    case pip
}

public enum GuideViewMode: String, CaseIterable, Codable, Sendable {
    case grid
    case list

    public var label: String {
        switch self {
        case .grid: return "Time Grid"
        case .list: return "Compact List"
        }
    }
}

public enum VideoAspectMode: String, CaseIterable, Codable, Sendable {
    case fit
    case fill
    case stretch

    public var label: String {
        switch self {
        case .fit: return "Fit"
        case .fill: return "Fill"
        case .stretch: return "Stretch"
        }
    }

    public var next: VideoAspectMode {
        switch self {
        case .fit: return .fill
        case .fill: return .stretch
        case .stretch: return .fit
        }
    }
}

public enum SleepTimerOption: Int, CaseIterable, Codable, Sendable {
    case off = 0
    case m15 = 15
    case m30 = 30
    case m60 = 60
    case m90 = 90
    case m120 = 120

    public var label: String {
        self == .off ? "Off" : "\(rawValue)m"
    }

    public var next: SleepTimerOption {
        let all = Self.allCases
        guard let idx = all.firstIndex(of: self) else { return .off }
        return all[(idx + 1) % all.count]
    }
}

public enum ScreensaverTimeout: Int, CaseIterable, Codable, Sendable {
    case off = 0
    case m3 = 3
    case m5 = 5
    case m10 = 10

    public var label: String {
        self == .off ? "Off (Apple Aerials)" : "\(rawValue) min"
    }

    public var next: ScreensaverTimeout {
        let all = Self.allCases
        guard let idx = all.firstIndex(of: self) else { return .off }
        return all[(idx + 1) % all.count]
    }
}

public struct MediaTrackOption: Identifiable, Hashable, Sendable {
    public let id: String
    public let title: String
    public let languageCode: String
    public let isSelected: Bool

    public init(id: String, title: String, languageCode: String = "", isSelected: Bool = false) {
        self.id = id
        self.title = title
        self.languageCode = languageCode
        self.isSelected = isSelected
    }
}

public struct TimelineBlock: Identifiable, Hashable, Sendable {
    public let id: String
    public let channelId: String
    public let programme: Programme?
    public let title: String
    public let start: Double
    public let end: Double
    public let widthFraction: Double
    public let isAiring: Bool
    public let isFallback: Bool

    public init(
        id: String,
        channelId: String,
        programme: Programme?,
        title: String,
        start: Double,
        end: Double,
        widthFraction: Double,
        isAiring: Bool,
        isFallback: Bool
    ) {
        self.id = id
        self.channelId = channelId
        self.programme = programme
        self.title = title
        self.start = start
        self.end = end
        self.widthFraction = widthFraction
        self.isAiring = isAiring
        self.isFallback = isFallback
    }
}

// MARK: - Enrollment & Config

public struct EnrollmentRequest: Codable, Sendable {
    public let installationId: String
    public let platform: String
    public let model: String
    public let appVersion: String

    public init(installationId: String, platform: String = "apple-tv", model: String = "Apple TV", appVersion: String) {
        self.installationId = installationId
        self.platform = platform
        self.model = model
        self.appVersion = appVersion
    }
}

public struct EnrollmentResponse: Codable, Sendable {
    public let pairingCode: String
    public let deviceToken: String
    public let expiresInSeconds: Int?
    public let pairUrl: String?
}

public struct HeartbeatResponse: Codable, Sendable {
    public let ok: Bool?
    public let configVersion: Int?
    public let pendingCommandsCount: Int?

    public init(ok: Bool? = true, configVersion: Int? = nil, pendingCommandsCount: Int? = nil) {
        self.ok = ok
        self.configVersion = configVersion
        self.pendingCommandsCount = pendingCommandsCount
    }
}

public struct DeviceCommand: Codable, Sendable, Identifiable {
    public let id: String
    public let command: String
    public let payload: [String: String]?

    enum CodingKeys: String, CodingKey {
        case id, command, type, payload
    }

    public init(id: String, command: String, payload: [String: String]? = nil) {
        self.id = id
        self.command = command
        self.payload = payload
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        let cmd = try c.decodeIfPresent(String.self, forKey: .command)
            ?? (try c.decodeIfPresent(String.self, forKey: .type))
            ?? ""
        self.command = cmd
        self.payload = try? c.decodeIfPresent([String: String].self, forKey: .payload)
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(command, forKey: .command)
        try c.encodeIfPresent(payload, forKey: .payload)
    }
}

public struct DeviceConfigResponse: Codable, Sendable {
    public let version: Int?
    public let playlistRevision: String?
    public let epgRevision: String?
    public let radioVersion: String?
    public let deviceName: String?
    public let guestName: String?
    public let playlistUrl: String?
    public let epgUrl: String?
    public let requestHeaders: [String: String]?
    public let weatherLocation: String?
    public let startDestination: String?
    public let captionsEnabled: Bool?
    public let captionsLanguage: String?
    public let appLanguage: String?
    public let resumeLastChannel: Bool?
    public let keepAwakeHome: Bool?
    public let homePreviewChannelId: String?
    public let osdTimeoutSeconds: Int?
    public let forceRefreshToken: String?
    public let commands: [DeviceCommand]?
    public let movies: [MovieItem]?
    public let guestExperience: HomeBrandingProfile?
}

public struct HomeBrandingProfile: Codable, Sendable {
    public let propertyName: String?
    public let welcomeMessage: String?
    public let logoUrl: String?
    public let heroImageUrl: String?
    public let wifiName: String?
    public let wifiInstructions: String?
    public let checkoutTime: String?
    public let frontDesk: String?
    public let noticeTitle: String?
    public let noticeBody: String?
    public let roomNumber: String?
}

// MARK: - Live Channels & EPG

public struct Channel: Identifiable, Hashable, Codable, Sendable {
    public let id: String
    public let tvgId: String
    public let number: String
    public let title: String
    public let group: String
    public let logoUrl: String
    public let streamUrl: String
    public let headers: [String: String]
    public let isLiveEvent: Bool
    public let eventLeague: String

    public init(
        id: String,
        tvgId: String,
        number: String,
        title: String,
        group: String,
        logoUrl: String = "",
        streamUrl: String,
        headers: [String: String] = [:],
        isLiveEvent: Bool = false,
        eventLeague: String = ""
    ) {
        self.id = id
        self.tvgId = tvgId
        self.number = number
        self.title = title
        self.group = group
        self.logoUrl = logoUrl
        self.streamUrl = streamUrl
        self.headers = headers
        self.isLiveEvent = isLiveEvent
        self.eventLeague = eventLeague
    }

    public var canonicalKey: String {
        let base = tvgId.trimmingCharacters(in: .whitespacesAndNewlines)
        return (base.isEmpty ? title : base).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }
}

public struct Programme: Identifiable, Hashable, Codable, Sendable {
    public let title: String
    public let description: String
    public let start: Double
    public let end: Double
    public let category: String?
    public let icon: String?
    public let isNew: Bool?
    public let isLive: Bool?
    public let quality: String?

    public var id: String { "\(Int(start))-\(Int(end))-\(title)" }

    public init(
        title: String,
        description: String = "",
        start: Double,
        end: Double,
        category: String? = nil,
        icon: String? = nil,
        isNew: Bool? = nil,
        isLive: Bool? = nil,
        quality: String? = nil
    ) {
        self.title = title
        self.description = description
        self.start = start
        self.end = end
        self.category = category
        self.icon = icon
        self.isNew = isNew
        self.isLive = isLive
        self.quality = quality
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.title = try c.decodeIfPresent(String.self, forKey: .title) ?? "Live Programming"
        self.description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        self.start = try c.decode(Double.self, forKey: .start)
        self.end = try c.decode(Double.self, forKey: .end)
        self.category = try c.decodeIfPresent(String.self, forKey: .category)
        self.icon = try c.decodeIfPresent(String.self, forKey: .icon)
        self.isNew = try c.decodeIfPresent(Bool.self, forKey: .isNew)
        self.isLive = try c.decodeIfPresent(Bool.self, forKey: .isLive)
        self.quality = try c.decodeIfPresent(String.self, forKey: .quality)
    }

    public func progress(at nowSeconds: Double = Date().timeIntervalSince1970) -> Double {
        let duration = max(1, end - start)
        return min(1, max(0, (nowSeconds - start) / duration))
    }

    public func isAiring(at nowSeconds: Double = Date().timeIntervalSince1970) -> Bool {
        start <= nowSeconds && end > nowSeconds
    }
}

public struct GuideSummary: Codable, Sendable {
    public let now: Programme?
    public let next: Programme?

    public init(now: Programme?, next: Programme?) {
        self.now = now
        self.next = next
    }
}

public struct GuideResponse: Codable, Sendable {
    public let generatedAt: Double?
    public let summaries: [String: GuideSummary]?
    public let programmes: [Programme]?
    public let guideError: String?
}

// MARK: - Movies & Series

public struct MovieItem: Identifiable, Hashable, Codable, Sendable {
    public let id: String
    public let title: String
    public let streamUrl: String
    public let posterUrl: String?
    public let backdropUrl: String?
    public let description: String?
    public let releaseYear: Int?
    public let runtimeMinutes: Int?
    public let genres: [String]?
    public let requestHeaders: [String: String]?
    public let seriesTitle: String?
    public let seasonNumber: Int?
    public let episodeNumber: Int?
    /// "youtube" for YouTube titles, which open in the YouTube app (tvOS can't embed YouTube's player).
    public let source: String?
    public let youtubeId: String?
    public let youtubePlaylistId: String?
    public let youtubeLive: Bool?

    public var isYouTube: Bool {
        source == "youtube" && !((youtubeId ?? "").isEmpty && (youtubePlaylistId ?? "").isEmpty)
    }

    public init(
        id: String,
        title: String,
        streamUrl: String,
        posterUrl: String? = nil,
        backdropUrl: String? = nil,
        description: String? = nil,
        releaseYear: Int? = nil,
        runtimeMinutes: Int? = nil,
        genres: [String]? = nil,
        requestHeaders: [String: String]? = nil,
        seriesTitle: String? = nil,
        seasonNumber: Int? = nil,
        episodeNumber: Int? = nil,
        source: String? = nil,
        youtubeId: String? = nil,
        youtubePlaylistId: String? = nil,
        youtubeLive: Bool? = nil
    ) {
        self.id = id
        self.title = title
        self.streamUrl = streamUrl
        self.posterUrl = posterUrl
        self.backdropUrl = backdropUrl
        self.description = description
        self.releaseYear = releaseYear
        self.runtimeMinutes = runtimeMinutes
        self.genres = genres
        self.requestHeaders = requestHeaders
        self.seriesTitle = seriesTitle
        self.seasonNumber = seasonNumber
        self.episodeNumber = episodeNumber
        self.source = source
        self.youtubeId = youtubeId
        self.youtubePlaylistId = youtubePlaylistId
        self.youtubeLive = youtubeLive
    }
}

// MARK: - Radio

public struct RadioStation: Identifiable, Hashable, Codable, Sendable {
    public let code: String
    public let name: String
    public let genre: String
    public let streamUrl: String
    public let logoUrl: String?
    public let epgChannelId: String?
    public let bitrateKbps: Int?
    public let requestHeaders: [String: String]?

    public var id: String { code.isEmpty ? streamUrl : code }
}

public struct RadioCatalogResponse: Codable, Sendable {
    public let stations: [RadioStation]?
}

// MARK: - Cloud Sync State

public struct VodProgressEntry: Hashable, Codable, Sendable {
    public let positionSec: Int
    public let durationSec: Int
    public let title: String?
    public let posterUrl: String?
    public let updatedAt: Int64
    public let completed: Bool?

    public init(
        positionSec: Int,
        durationSec: Int,
        title: String? = nil,
        posterUrl: String? = nil,
        updatedAt: Int64,
        completed: Bool? = nil
    ) {
        self.positionSec = positionSec
        self.durationSec = durationSec
        self.title = title
        self.posterUrl = posterUrl
        self.updatedAt = updatedAt
        self.completed = completed
    }
}

public struct ProgramReminder: Identifiable, Hashable, Codable, Sendable {
    public let id: String
    public let channelKey: String
    public let channelTitle: String
    public let channelNum: String?
    public let programTitle: String
    public let startMs: Int64
    public let stopMs: Int64

    public init(
        id: String,
        channelKey: String,
        channelTitle: String,
        channelNum: String? = nil,
        programTitle: String,
        startMs: Int64,
        stopMs: Int64
    ) {
        self.id = id
        self.channelKey = channelKey
        self.channelTitle = channelTitle
        self.channelNum = channelNum
        self.programTitle = programTitle
        self.startMs = startMs
        self.stopMs = stopMs
    }
}

public struct SubscriberSyncState: Codable, Sendable, Equatable {
    public var favorites: [String]
    public var vodProgress: [String: VodProgressEntry]
    public var reminders: [ProgramReminder]
    public var updatedAt: String?

    public init(
        favorites: [String] = [],
        vodProgress: [String: VodProgressEntry] = [:],
        reminders: [ProgramReminder] = [],
        updatedAt: String? = nil
    ) {
        self.favorites = favorites
        self.vodProgress = vodProgress
        self.reminders = reminders
        self.updatedAt = updatedAt
    }
}

public struct SyncStateEnvelope: Codable, Sendable {
    public let syncState: SubscriberSyncState
}

// MARK: - Sports & Weather

public struct SportsTeam: Hashable, Sendable {
    public let name: String
    public let abbr: String
    public let score: String
    public let logoUrl: String?
    public let record: String

    public init(name: String, abbr: String, score: String, logoUrl: String? = nil, record: String = "") {
        self.name = name
        self.abbr = abbr
        self.score = score
        self.logoUrl = logoUrl
        self.record = record
    }
}

public struct SportsGame: Identifiable, Hashable, Sendable {
    public let id: String
    public let league: String
    public let away: SportsTeam
    public let home: SportsTeam
    public let statusText: String
    public let isLive: Bool
    public let isFinal: Bool
    public let broadcast: String

    public init(
        id: String,
        league: String,
        away: SportsTeam,
        home: SportsTeam,
        statusText: String,
        isLive: Bool,
        isFinal: Bool,
        broadcast: String
    ) {
        self.id = id
        self.league = league
        self.away = away
        self.home = home
        self.statusText = statusText
        self.isLive = isLive
        self.isFinal = isFinal
        self.broadcast = broadcast
    }
}

public struct WeatherDay: Identifiable, Hashable, Sendable {
    public let id: String
    public let dayLabel: String
    public let code: Int
    public let highF: Int
    public let lowF: Int

    public init(id: String, dayLabel: String, code: Int, highF: Int, lowF: Int) {
        self.id = id
        self.dayLabel = dayLabel
        self.code = code
        self.highF = highF
        self.lowF = lowF
    }
}

public struct WeatherSnapshot: Hashable, Sendable {
    public let location: String
    public let tempF: Int
    public let feelsLikeF: Int
    public let humidity: Int
    public let windMph: Int
    public let code: Int
    public let forecast: [WeatherDay]

    public init(
        location: String,
        tempF: Int,
        feelsLikeF: Int,
        humidity: Int,
        windMph: Int,
        code: Int,
        forecast: [WeatherDay]
    ) {
        self.location = location
        self.tempF = tempF
        self.feelsLikeF = feelsLikeF
        self.humidity = humidity
        self.windMph = windMph
        self.code = code
        self.forecast = forecast
    }
}
