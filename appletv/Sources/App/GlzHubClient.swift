import Foundation
import GlzTVCore
import zlib

enum GlzHubError: LocalizedError {
    case unauthorized
    case httpStatus(Int, String)
    case invalidURL

    var errorDescription: String? {
        switch self {
        case .unauthorized: return "Device is not paired yet."
        case .httpStatus(let code, let msg): return msg.isEmpty ? "HTTP \(code)" : msg
        case .invalidURL: return "Invalid server URL."
        }
    }
}

final class GlzHubClient {
    let baseURL: URL
    private let session: URLSession
    private let decoder = JSONDecoder()
    private let encoder = JSONEncoder()

    init(baseURLString: String = "https://glzhub.glztech.com") {
        self.baseURL = URL(string: baseURLString) ?? URL(string: "https://glzhub.glztech.com")!
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 35
        config.timeoutIntervalForResource = 75
        self.session = URLSession(configuration: config)
    }

    // MARK: - Pairing & Config

    func enroll(installationId: String, model: String, appVersion: String) async throws -> EnrollmentResponse {
        let payload = EnrollmentRequest(
            installationId: installationId,
            platform: "apple-tv",
            model: model,
            appVersion: appVersion
        )
        let data = try await send(path: "/api/v1/enrollment", method: "POST", token: nil, body: try encoder.encode(payload))
        return try decoder.decode(EnrollmentResponse.self, from: data)
    }

    func fetchConfig(token: String) async throws -> DeviceConfigResponse {
        let data = try await send(path: "/api/v1/devices/config", method: "GET", token: token)
        return try decoder.decode(DeviceConfigResponse.self, from: data)
    }

    func fetchPlaylist(urlString: String, token: String, headers: [String: String]) async throws -> String {
        guard let url = URL(string: urlString) else { throw GlzHubError.invalidURL }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        req.cachePolicy = .reloadIgnoringLocalCacheData
        if url.host == baseURL.host {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        } else {
            for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        }
        let (data, response) = try await session.data(for: req)
        guard let http = response as? HTTPURLResponse else { throw GlzHubError.httpStatus(0, "No HTTP response") }
        if http.statusCode == 401 { throw GlzHubError.unauthorized }
        guard (200...299).contains(http.statusCode) else {
            throw GlzHubError.httpStatus(http.statusCode, "Playlist fetch failed (\(http.statusCode))")
        }
        return String(data: data, encoding: .utf8) ?? ""
    }

    func fetchGuide(token: String, channelId: String? = nil) async throws -> GuideResponse {
        var path = "/api/v1/devices/guide"
        if let channelId, !channelId.isEmpty,
           let encoded = channelId.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) {
            path += "?channel=\(encoded)"
        }
        let data = try await send(path: path, method: "GET", token: token)
        return try decoder.decode(GuideResponse.self, from: data)
    }

    func fetchDirectXmltv(urlString: String, token: String, headers: [String: String]) async throws -> Data {
        guard let url = URL(string: urlString) else { throw GlzHubError.invalidURL }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        req.cachePolicy = .reloadIgnoringLocalCacheData
        req.setValue("application/xml,text/xml,application/gzip,*/*", forHTTPHeaderField: "Accept")
        if url.host == baseURL.host {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        } else {
            for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        }
        let (rawData, response) = try await session.data(for: req)
        guard let http = response as? HTTPURLResponse else { throw GlzHubError.httpStatus(0, "No HTTP response") }
        guard (200...299).contains(http.statusCode) else {
            throw GlzHubError.httpStatus(http.statusCode, "EPG fetch failed (\(http.statusCode))")
        }
        return Self.gunzipIfNeeded(rawData)
    }

    private static func gunzipIfNeeded(_ data: Data) -> Data {
        guard data.count >= 2, data[data.startIndex] == 0x1f, data[data.index(after: data.startIndex)] == 0x8b else {
            return data
        }
        let maxDecompressedBytes = 55 * 1024 * 1024
        var stream = z_stream()
        let initStatus = inflateInit2_(&stream, MAX_WBITS + 32, ZLIB_VERSION, Int32(MemoryLayout<z_stream>.size))
        guard initStatus == Z_OK else { return data }
        defer { inflateEnd(&stream) }

        var output = Data()
        output.reserveCapacity(min(data.count * 6, 4 * 1024 * 1024))
        let chunkSize = 65_536
        var chunk = [UInt8](repeating: 0, count: chunkSize)

        let success: Bool = data.withUnsafeBytes { rawBuf in
            guard let srcBase = rawBuf.bindMemory(to: Bytef.self).baseAddress else { return false }
            stream.next_in = UnsafeMutablePointer(mutating: srcBase)
            stream.avail_in = uInt(data.count)

            while true {
                let status: Int32 = chunk.withUnsafeMutableBytes { outBuf in
                    guard let dstBase = outBuf.bindMemory(to: Bytef.self).baseAddress else { return Z_MEM_ERROR }
                    stream.next_out = dstBase
                    stream.avail_out = uInt(chunkSize)
                    return inflate(&stream, Z_NO_FLUSH)
                }
                let produced = chunkSize - Int(stream.avail_out)
                if produced > 0 {
                    output.append(chunk, count: produced)
                    if output.count > maxDecompressedBytes { return true }
                }
                if status == Z_STREAM_END {
                    return true
                }
                if status != Z_OK {
                    return !output.isEmpty
                }
            }
        }
        return success && !output.isEmpty ? output : data
    }

    func fetchRadioStations(token: String) async throws -> [RadioStation] {
        let data = try await send(path: "/api/v1/devices/radio-streams", method: "GET", token: token)
        let resp = try decoder.decode(RadioCatalogResponse.self, from: data)
        return resp.stations ?? []
    }

    func fetchSyncState(token: String) async throws -> SubscriberSyncState {
        let data = try await send(path: "/api/v1/devices/sync-state", method: "GET", token: token)
        let env = try decoder.decode(SyncStateEnvelope.self, from: data)
        return env.syncState
    }

    func pushSyncState(token: String, payload: [String: Any]) async throws -> SubscriberSyncState {
        let body = try JSONSerialization.data(withJSONObject: payload, options: [])
        let data = try await send(path: "/api/v1/devices/sync-state", method: "PUT", token: token, body: body)
        let env = try decoder.decode(SyncStateEnvelope.self, from: data)
        return env.syncState
    }

    @discardableResult
    func sendHeartbeat(
        token: String,
        appVersion: String,
        activityType: String,
        activityLabel: String? = nil,
        syncStatus: String? = nil,
        syncProgress: Int? = nil,
        syncMessage: String? = nil
    ) async -> HeartbeatResponse? {
        var activity: [String: Any] = [
            "type": activityType,
            "label": activityLabel ?? ""
        ]
        // Apple TV plays one live stream at a time (no multi-view). GLZ Hub uses this to share the
        // provider's concurrent stream limit with web viewers.
        if activityType == "channel" { activity["streams"] = 1 }
        var payload: [String: Any] = [
            "appVersion": appVersion,
            "activity": activity
        ]
        if let syncStatus, let syncProgress {
            payload["sync"] = [
                "status": syncStatus,
                "progress": syncProgress,
                "message": syncMessage ?? ""
            ]
        }
        guard let body = try? JSONSerialization.data(withJSONObject: payload, options: []),
              let data = try? await send(path: "/api/v1/devices/heartbeat", method: "POST", token: token, body: body) else {
            return nil
        }
        return try? decoder.decode(HeartbeatResponse.self, from: data)
    }

    // MARK: - Live Sports (ESPN)

    func fetchSportsScoreboard() async -> [SportsGame] {
        let leagues: [(String, String)] = [
            ("NBA", "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard"),
            ("NFL", "https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard"),
            ("MLB", "https://site.api.espn.com/apis/site/v2/sports/baseball/mlb/scoreboard"),
            ("NHL", "https://site.api.espn.com/apis/site/v2/sports/hockey/nhl/scoreboard"),
            ("NCAAF", "https://site.api.espn.com/apis/site/v2/sports/football/college-football/scoreboard"),
            ("NCAAB", "https://site.api.espn.com/apis/site/v2/sports/basketball/mens-college-basketball/scoreboard"),
            ("MLS", "https://site.api.espn.com/apis/site/v2/sports/soccer/usa.1/scoreboard"),
            ("EPL", "https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard"),
            ("UCL", "https://site.api.espn.com/apis/site/v2/sports/soccer/uefa.champions/scoreboard")
        ]
        var allGames: [SportsGame] = []
        await withTaskGroup(of: [SportsGame].self) { group in
            for (league, urlStr) in leagues {
                group.addTask {
                    await self.fetchLeagueGames(league: league, urlString: urlStr)
                }
            }
            for await batch in group {
                allGames.append(contentsOf: batch)
            }
        }
        return allGames.sorted { lhs, rhs in
            if lhs.isLive != rhs.isLive { return lhs.isLive }
            if lhs.isFinal != rhs.isFinal { return !lhs.isFinal }
            return lhs.league < rhs.league
        }
    }

    private func fetchLeagueGames(league: String, urlString: String) async -> [SportsGame] {
        guard let url = URL(string: urlString),
              let (data, _) = try? await session.data(from: url),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let events = root["events"] as? [[String: Any]] else {
            return []
        }
        var results: [SportsGame] = []
        for event in events {
            let id = "\(league)-\(event["id"] as? String ?? UUID().uuidString)"
            guard let comps = event["competitions"] as? [[String: Any]], let comp = comps.first,
                  let competitors = comp["competitors"] as? [[String: Any]], competitors.count >= 2 else { continue }
            let awayObj = competitors.first { ($0["homeAway"] as? String) == "away" } ?? competitors[0]
            let homeObj = competitors.first { ($0["homeAway"] as? String) == "home" } ?? competitors[1]
            let statusObj = (comp["status"] as? [String: Any])?["type"] as? [String: Any]
            let stateStr = (statusObj?["state"] as? String ?? "").lowercased()
            let statusText = statusObj?["shortDetail"] as? String ?? statusObj?["description"] as? String ?? ""
            var broadcast = ""
            if let bcs = comp["broadcasts"] as? [[String: Any]], let first = bcs.first,
               let names = first["names"] as? [String] {
                broadcast = names.joined(separator: " / ")
            }
            results.append(SportsGame(
                id: id,
                league: league,
                away: parseTeam(awayObj),
                home: parseTeam(homeObj),
                statusText: statusText,
                isLive: stateStr == "in",
                isFinal: stateStr == "post",
                broadcast: broadcast
            ))
        }
        return results
    }

    private func parseTeam(_ obj: [String: Any]) -> SportsTeam {
        let team = obj["team"] as? [String: Any] ?? [:]
        let name = team["shortDisplayName"] as? String ?? team["displayName"] as? String ?? "Team"
        let abbr = team["abbreviation"] as? String ?? String(name.prefix(3)).uppercased()
        let score = obj["score"] as? String ?? ""
        let logo = team["logo"] as? String
        let records = obj["records"] as? [[String: Any]]
        let record = records?.first?["summary"] as? String ?? ""
        return SportsTeam(name: name, abbr: abbr, score: score, logoUrl: logo, record: record)
    }

    // MARK: - Local Weather (Open-Meteo)

    func fetchWeather(location: String) async -> WeatherSnapshot? {
        let cleanLoc = location.trimmingCharacters(in: .whitespacesAndNewlines)
        let query = cleanLoc.isEmpty ? "San Juan" : cleanLoc
        guard let enc = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let geoURL = URL(string: "https://geocoding-api.open-meteo.com/v1/search?name=\(enc)&count=1&language=en&format=json"),
              let (geoData, _) = try? await session.data(from: geoURL),
              let geoRoot = try? JSONSerialization.jsonObject(with: geoData) as? [String: Any],
              let geoResults = geoRoot["results"] as? [[String: Any]],
              let first = geoResults.first,
              let lat = first["latitude"] as? Double,
              let lon = first["longitude"] as? Double else {
            return nil
        }
        let city = first["name"] as? String ?? query
        let wURLStr = "https://api.open-meteo.com/v1/forecast?latitude=\(lat)&longitude=\(lon)&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=5"
        guard let wURL = URL(string: wURLStr),
              let (wData, _) = try? await session.data(from: wURL),
              let root = try? JSONSerialization.jsonObject(with: wData) as? [String: Any],
              let cur = root["current"] as? [String: Any] else {
            return nil
        }

        var forecast: [WeatherDay] = []
        if let daily = root["daily"] as? [String: Any],
           let times = daily["time"] as? [String],
           let codes = daily["weather_code"] as? [Int],
           let highs = daily["temperature_2m_max"] as? [Double],
           let lows = daily["temperature_2m_min"] as? [Double] {
            let df = DateFormatter()
            df.dateFormat = "yyyy-MM-dd"
            let dayFmt = DateFormatter()
            dayFmt.dateFormat = "EEE"
            for i in 0..<min(times.count, min(codes.count, min(highs.count, lows.count))) {
                let label = df.date(from: times[i]).map { dayFmt.string(from: $0).uppercased() } ?? String(times[i].suffix(2))
                forecast.append(WeatherDay(id: times[i], dayLabel: label, code: codes[i], highF: Int(round(highs[i])), lowF: Int(round(lows[i]))))
            }
        }

        return WeatherSnapshot(
            location: city,
            tempF: Int(round((cur["temperature_2m"] as? Double) ?? 75)),
            feelsLikeF: Int(round((cur["apparent_temperature"] as? Double) ?? 75)),
            humidity: Int(round((cur["relative_humidity_2m"] as? Double) ?? 60)),
            windMph: Int(round((cur["wind_speed_10m"] as? Double) ?? 8)),
            code: (cur["weather_code"] as? Int) ?? 0,
            forecast: forecast
        )
    }

    // MARK: - Transport Helper

    private func send(path: String, method: String, token: String?, body: Data? = nil) async throws -> Data {
        guard let url = URL(string: path, relativeTo: baseURL) else { throw GlzHubError.invalidURL }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.cachePolicy = .reloadIgnoringLocalCacheData
        if let token, !token.isEmpty {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let body {
            req.httpBody = body
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let (data, response) = try await session.data(for: req)
        guard let http = response as? HTTPURLResponse else {
            throw GlzHubError.httpStatus(0, "Invalid network response")
        }
        if http.statusCode == 401 {
            throw GlzHubError.unauthorized
        }
        guard (200...299).contains(http.statusCode) else {
            let errObj = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
            let msg = errObj?["error"] as? String ?? "Request failed (\(http.statusCode))"
            throw GlzHubError.httpStatus(http.statusCode, msg)
        }
        return data
    }
}
