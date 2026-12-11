import Foundation

public enum M3UParser {
    public static func extractEpgUrl(_ text: String) -> String? {
        for rawLine in text.components(separatedBy: .newlines).prefix(5) {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.hasPrefix("#EXTM3U") {
                let first = attribute("x-tvg-url", in: line)
                let url = first.isEmpty ? attribute("url-tvg", in: line) : first
                if !url.isEmpty { return url }
            }
        }
        return nil
    }

    public static func parse(_ text: String, defaultHeaders: [String: String] = [:]) -> [Channel] {
        var channels: [Channel] = []
        var pendingInfo: String?
        var pendingHeaders = defaultHeaders
        var autoNumber = 1

        for rawLine in text.components(separatedBy: .newlines) {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty { continue }

            if line.hasPrefix("#EXTINF:") {
                pendingInfo = line
                pendingHeaders = defaultHeaders
            } else if line.hasPrefix("#EXTVLCOPT:") {
                let opt = String(line.dropFirst("#EXTVLCOPT:".count))
                if opt.lowercased().hasPrefix("http-user-agent=") {
                    pendingHeaders["User-Agent"] = String(opt.dropFirst("http-user-agent=".count))
                } else if opt.lowercased().hasPrefix("http-referrer=") {
                    pendingHeaders["Referer"] = String(opt.dropFirst("http-referrer=".count))
                }
            } else if !line.hasPrefix("#"), let info = pendingInfo {
                defer {
                    pendingInfo = nil
                    pendingHeaders = defaultHeaders
                }
                guard line.lowercased().hasPrefix("http://") || line.lowercased().hasPrefix("https://") else {
                    continue
                }
                if attribute("radio", in: info).lowercased() == "true" {
                    continue
                }
                let rawTitle = decodeEntities(extractTitle(from: info))
                let title = rawTitle.isEmpty ? "Live Channel \(autoNumber)" : rawTitle
                let tvgId = decodeEntities(attribute("tvg-id", in: info))
                let logo = decodeEntities(attribute("tvg-logo", in: info))
                let group = decodeEntities(attribute("group-title", in: info))
                let chNo = decodeEntities(attribute("tvg-chno", in: info))
                let eventTitle = decodeEntities(attribute("x-event-title", in: info))
                let eventLeague = decodeEntities(attribute("x-event-league", in: info))
                let isEvent = !eventTitle.isEmpty || group.lowercased().contains("live event")

                let number = chNo.isEmpty ? "\(autoNumber)" : chNo
                let stableId = tvgId.isEmpty ? "\(number):\(title)" : tvgId
                channels.append(
                    Channel(
                        id: stableId,
                        tvgId: tvgId,
                        number: number,
                        title: title,
                        group: group.isEmpty ? "Live TV" : group,
                        logoUrl: logo,
                        streamUrl: line,
                        headers: pendingHeaders,
                        isLiveEvent: isEvent,
                        eventLeague: eventLeague
                    )
                )
                autoNumber += 1
            }
        }
        return channels
    }

    private static func decodeEntities(_ s: String) -> String {
        s.replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&apos;", with: "'")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
    }

    private static func attribute(_ key: String, in line: String) -> String {
        let pattern = "(?:^|\\s)" + NSRegularExpression.escapedPattern(for: key) + "=[\"']([^\"']*)[\"']"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return ""
        }
        let range = NSRange(line.startIndex..., in: line)
        guard let match = regex.firstMatch(in: line, range: range),
              let valueRange = Range(match.range(at: 1), in: line) else {
            return ""
        }
        return String(line[valueRange]).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func extractTitle(from line: String) -> String {
        var inQuotes = false
        var lastComma: String.Index?
        for idx in line.indices {
            let ch = line[idx]
            if ch == "\"" {
                inQuotes.toggle()
            } else if ch == "," && !inQuotes {
                lastComma = idx
            }
        }
        guard let comma = lastComma else { return "" }
        let after = line.index(after: comma)
        return String(line[after...]).trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
