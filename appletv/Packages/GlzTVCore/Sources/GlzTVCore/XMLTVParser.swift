import Foundation

public struct ParsedXmltvResult: Sendable {
    public let summaries: [String: GuideSummary]
    public let schedulesByChannelId: [String: [Programme]]
    public let totalProgrammes: Int
    public let matchedChannels: Int
}

/// Fast streaming XMLTV parser for Apple TV (tvOS) & macOS tests.
/// Matches Android TV & GlzHub EPG matching rules: exact tvg-id, case-insensitive tvg-id,
/// display-name match, clean name match, and core channel name match.
public enum XMLTVParser {
    private static let genericNames: Set<String> = ["sportsppv", "ppv", "liveevent", "liveevents"]
    private static let genericSuffixes: Set<String> = [
        "hd", "sd", "fhd", "uhd", "4k", "hevc", "raw", "tv", "channel", "ch",
        "us", "usa", "east", "west", "network", "net", "live"
    ]

    public static func parse(
        data: Data,
        channels: [Channel],
        nowSeconds: Double = Date().timeIntervalSince1970
    ) -> ParsedXmltvResult {
        let delegate = SaxDelegate(nowSeconds: nowSeconds)
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        parser.shouldProcessNamespaces = false
        parser.parse()

        // Build alias lookup tables from XMLTV <channel> and <programme> ids
        var guideIds = Set<String>()
        var guideIdsLower: [String: String] = [:]
        var namesMap: [String: String] = [:]
        var coreNamesMap: [String: String] = [:]

        func registerName(_ raw: String, id: String) {
            let norm = normalizeAlphaNum(raw)
            if !norm.isEmpty && !genericNames.contains(norm) && namesMap[norm] == nil {
                namesMap[norm] = id
            }
            let core = coreChannelName(raw)
            if core.count >= 2 && !genericNames.contains(core) && coreNamesMap[core] == nil {
                coreNamesMap[core] = id
            }
        }

        for (cid, displayNames) in delegate.channelDisplayNames {
            guideIds.insert(cid)
            if guideIdsLower[cid.lowercased()] == nil { guideIdsLower[cid.lowercased()] = cid }
            for dn in displayNames {
                registerName(dn, id: cid)
                registerName(cleanChannelName(dn), id: cid)
            }
            registerName(cid, id: cid)
        }
        let programmeChannelIds = Set(delegate.programmesByXmlChannel.keys)
        for pid in programmeChannelIds {
            guideIds.insert(pid)
            if guideIdsLower[pid.lowercased()] == nil { guideIdsLower[pid.lowercased()] = pid }
        }

        var summaries: [String: GuideSummary] = [:]
        var schedules: [String: [Programme]] = [:]
        var matched = 0

        for ch in channels {
            let resolvedXmlId = resolveXmlChannelId(
                channel: ch,
                programmeChannelIds: programmeChannelIds,
                guideIdsLower: guideIdsLower,
                namesMap: namesMap,
                coreNamesMap: coreNamesMap
            )
            guard let xmlId = resolvedXmlId,
                  let rawList = delegate.programmesByXmlChannel[xmlId],
                  !rawList.isEmpty else {
                continue
            }
            let sorted = rawList.sorted { $0.start == $1.start ? $0.end < $1.end : $0.start < $1.start }
            let nowProg = sorted.last { $0.start <= nowSeconds && $0.end > nowSeconds }
            let nextProg = sorted.first { $0.start > nowSeconds }
            if nowProg != nil || nextProg != nil {
                matched += 1
            }
            let summary = GuideSummary(now: nowProg, next: nextProg)
            summaries[ch.id] = summary
            if !ch.tvgId.isEmpty { summaries[ch.tvgId] = summary }
            summaries[ch.canonicalKey] = summary
            schedules[ch.id] = Array(sorted.prefix(96))
        }

        return ParsedXmltvResult(
            summaries: summaries,
            schedulesByChannelId: schedules,
            totalProgrammes: delegate.totalProgrammes,
            matchedChannels: matched
        )
    }

    private static func resolveXmlChannelId(
        channel: Channel,
        programmeChannelIds: Set<String>,
        guideIdsLower: [String: String],
        namesMap: [String: String],
        coreNamesMap: [String: String]
    ) -> String? {
        let candidates = [channel.tvgId, channel.id].filter { !$0.isEmpty }
        for cand in candidates {
            if programmeChannelIds.contains(cand) { return cand }
            if let ci = guideIdsLower[cand.lowercased()], programmeChannelIds.contains(ci) { return ci }
        }
        let cleanTitle = normalizeAlphaNum(cleanChannelName(channel.title))
        let rawTitle = normalizeAlphaNum(channel.title)
        if genericNames.contains(cleanTitle) || genericNames.contains(rawTitle) { return nil }

        let idNorms = candidates.flatMap { [normalizeAlphaNum(cleanChannelName($0)), normalizeAlphaNum($0)] }
        for key in [cleanTitle, rawTitle] + idNorms where !key.isEmpty {
            if let hit = namesMap[key], programmeChannelIds.contains(hit) { return hit }
        }
        for raw in [channel.title] + candidates {
            let core = coreChannelName(raw)
            if core.count >= 2, let hit = coreNamesMap[core], programmeChannelIds.contains(hit) {
                return hit
            }
        }
        return nil
    }

    public static func parseXmltvDate(_ raw: String) -> Double? {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard s.count >= 8 else { return nil }
        let parts = s.split(maxSplits: 1, omittingEmptySubsequences: true) { $0 == " " || $0 == "\t" }
        var digits = String(parts[0])
        var tzPart = parts.count > 1 ? String(parts[1]).trimmingCharacters(in: .whitespaces) : ""

        // Handle compact ISO-like Z or +/- attached directly to digits
        if tzPart.isEmpty, let tzIdx = digits.firstIndex(where: { $0 == "Z" || $0 == "z" || $0 == "+" || $0 == "-" }) {
            tzPart = String(digits[tzIdx...])
            digits = String(digits[..<tzIdx])
        }

        let cleanDigits = digits.filter(\.isNumber)
        guard cleanDigits.count >= 8 else { return nil }
        let padded = cleanDigits.padding(toLength: 14, withPad: "0", startingAt: 0)
        let chars = Array(padded)
        guard
            let year = Int(String(chars[0..<4])),
            let month = Int(String(chars[4..<6])),
            let day = Int(String(chars[6..<8])),
            let hour = Int(String(chars[8..<10])),
            let minute = Int(String(chars[10..<12])),
            let second = Int(String(chars[12..<14])),
            (1...12).contains(month), (1...31).contains(day),
            (0...23).contains(hour), (0...59).contains(minute), (0...59).contains(second)
        else { return nil }

        var comps = DateComponents()
        comps.calendar = Calendar(identifier: .gregorian)
        comps.timeZone = TimeZone(secondsFromGMT: 0)
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = hour
        comps.minute = minute
        comps.second = second
        guard let utcDate = comps.date else { return nil }

        var offsetSec = 0
        let tzClean = tzPart.replacingOccurrences(of: ":", with: "").uppercased()
        if tzClean.hasPrefix("+") || tzClean.hasPrefix("-") {
            let sign = tzClean.hasPrefix("-") ? -1 : 1
            let tzDigits = Array(tzClean.dropFirst())
            if tzDigits.count >= 2, let h = Int(String(tzDigits[0..<2])) {
                let m = tzDigits.count >= 4 ? (Int(String(tzDigits[2..<4])) ?? 0) : 0
                offsetSec = sign * (h * 3600 + m * 60)
            }
        }
        return utcDate.timeIntervalSince1970 - Double(offsetSec)
    }

    static func cleanChannelName(_ raw: String) -> String {
        raw.replacingOccurrences(of: "^(?:ch\\s*)?\\d+\\s*[·.\\-:|\\s]\\s*", with: "", options: [.regularExpression, .caseInsensitive])
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func normalizeAlphaNum(_ raw: String) -> String {
        raw.lowercased().filter { $0.isLetter || $0.isNumber }
    }

    static func coreChannelName(_ raw: String) -> String {
        let cleaned = cleanChannelName(raw).lowercased()
        let tokens = cleaned.components(separatedBy: CharacterSet.alphanumerics.inverted).filter { !$0.isEmpty }
        let stripped = tokens.filter { !genericSuffixes.contains($0) }
        return (stripped.isEmpty ? tokens : stripped).joined()
    }

    private final class SaxDelegate: NSObject, XMLParserDelegate {
        let nowSeconds: Double
        let cutoffStart: Double
        let cutoffEnd: Double

        var channelDisplayNames: [String: [String]] = [:]
        var programmesByXmlChannel: [String: [Programme]] = [:]
        var totalProgrammes = 0

        private var activeChannelId: String?
        private var progChannelId: String?
        private var progStart: Double = 0
        private var progEnd: Double = 0
        private var progTitle: String = ""
        private var progDesc: String = ""
        private var progCategory: String = ""
        private var progIcon: String = ""
        private var progIsNew: Bool = false
        private var progIsLive: Bool = false
        private var progQuality: String = ""
        private var activeTag: String?
        private var buffer: String = ""

        init(nowSeconds: Double) {
            self.nowSeconds = nowSeconds
            self.cutoffStart = nowSeconds - 3600
            self.cutoffEnd = nowSeconds + 24 * 3600
        }

        func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
            let tag = elementName.lowercased()
            switch tag {
            case "channel":
                activeChannelId = attributeDict["id"]?.trimmingCharacters(in: .whitespacesAndNewlines)
            case "programme":
                progChannelId = attributeDict["channel"]?.trimmingCharacters(in: .whitespacesAndNewlines)
                progStart = XMLTVParser.parseXmltvDate(attributeDict["start"] ?? "") ?? 0
                progEnd = XMLTVParser.parseXmltvDate(attributeDict["stop"] ?? "") ?? (progStart > 0 ? progStart + 3600 : 0)
                progTitle = ""
                progDesc = ""
                progCategory = ""
                progIcon = ""
                progIsNew = false
                progIsLive = false
                progQuality = ""
            case "icon":
                if progChannelId != nil, progIcon.isEmpty,
                   let src = attributeDict["src"]?.trimmingCharacters(in: .whitespacesAndNewlines),
                   src.lowercased().hasPrefix("http://") || src.lowercased().hasPrefix("https://") {
                    progIcon = src
                }
            case "new", "premiere":
                if progChannelId != nil { progIsNew = true }
            case "live":
                if progChannelId != nil { progIsLive = true }
            case "display-name", "title", "desc", "category", "quality":
                activeTag = tag
                buffer = ""
            default:
                break
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            if activeTag != nil {
                buffer.append(string)
            }
        }

        func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
            let tag = elementName.lowercased()
            let text = buffer.trimmingCharacters(in: .whitespacesAndNewlines)
            switch tag {
            case "display-name":
                if let cid = activeChannelId, !text.isEmpty {
                    channelDisplayNames[cid, default: []].append(text)
                }
            case "title":
                if progChannelId != nil, progTitle.isEmpty, !text.isEmpty { progTitle = text }
            case "desc":
                if progChannelId != nil, progDesc.isEmpty, !text.isEmpty { progDesc = text }
            case "category":
                if progChannelId != nil, progCategory.isEmpty, !text.isEmpty { progCategory = text }
            case "quality":
                if progChannelId != nil, progQuality.isEmpty, !text.isEmpty { progQuality = text.uppercased() }
            case "channel":
                activeChannelId = nil
            case "programme":
                if let cid = progChannelId, !cid.isEmpty, progStart > 0, progEnd > progStart {
                    totalProgrammes += 1
                    if progEnd > cutoffStart && progStart < cutoffEnd {
                        let p = Programme(
                            title: progTitle.isEmpty ? "Live Programming" : progTitle,
                            description: progDesc,
                            start: progStart,
                            end: progEnd,
                            category: progCategory.isEmpty ? nil : progCategory,
                            icon: progIcon.isEmpty ? nil : progIcon,
                            isNew: progIsNew ? true : nil,
                            isLive: progIsLive ? true : nil,
                            quality: progQuality.isEmpty ? nil : progQuality
                        )
                        programmesByXmlChannel[cid, default: []].append(p)
                    }
                }
                progChannelId = nil
            default:
                break
            }
            if activeTag == tag {
                activeTag = nil
                buffer = ""
            }
        }
    }
}
