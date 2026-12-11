import SwiftUI
import GlzTVCore

struct GuideView: View {
    @EnvironmentObject var app: AppState
    let isLiveBackdropActive: Bool

    @State private var selectedCategory: String = "ALL"
    @State private var previewedChannel: Channel?
    @State private var previewedProgramme: Programme?
    @State private var scheduleChannel: Channel?
    @State private var windowOffsetHours: Int = 0
    @FocusState private var focusedKey: String?

    private let channelColumnWidth: CGFloat = 340
    private let timelineTrackWidth: CGFloat = 1380

    private var categories: [String] {
        var groups: [String] = []
        for ch in app.channels where !groups.contains(ch.group) {
            groups.append(ch.group)
        }
        return ["ALL", "FAVORITES"] + groups
    }

    private var filteredChannels: [Channel] {
        app.channels.filter { ch in
            if selectedCategory == "ALL" { return true }
            if selectedCategory == "FAVORITES" { return app.isFavorite(ch) }
            return ch.group == selectedCategory
        }
    }

    private var bannerChannel: Channel? {
        previewedChannel ?? app.activeLiveChannel ?? filteredChannels.first
    }

    private var gridWindowStart: Double {
        floorToHalfHour(Date().timeIntervalSince1970) + Double(windowOffsetHours * 3600)
    }

    private var timelineSlots: [Double] {
        buildTimelineSlots(windowStart: gridWindowStart, windowMinutes: 180)
    }

    var body: some View {
        VStack(spacing: 18) {
            if let ch = bannerChannel {
                guideDetailBanner(channel: ch, focusedProgramme: previewedProgramme)
            }

            // Category Pills + Grid/List Mode Toggle + Timeline Scrub Controls
            HStack(spacing: 16) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(categories, id: \.self) { cat in
                            let label = cat == "ALL"
                                ? "All (\(app.channels.count))"
                                : (cat == "FAVORITES" ? "★ Favorites (\(app.syncState.favorites.count))" : cat)
                            Button(label) {
                                selectedCategory = cat
                                app.touchUserInteraction()
                            }
                            .buttonStyle(GlzFilterPillStyle(isSelected: selectedCategory == cat))
                        }
                    }
                    .padding(.vertical, 6)
                }
                .safeScrollClipDisabled()

                HStack(spacing: 10) {
                    if app.guideViewMode == .grid {
                        Button {
                            windowOffsetHours = max(0, windowOffsetHours - 2)
                            app.touchUserInteraction()
                        } label: {
                            Image(systemName: "chevron.left")
                        }
                        .buttonStyle(GlzGlassIconButtonStyle(size: 44))
                        .disabled(windowOffsetHours == 0)

                        Button(windowOffsetHours == 0 ? "Now" : "+\(windowOffsetHours)h") {
                            windowOffsetHours = 0
                            app.touchUserInteraction()
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))

                        Button {
                            windowOffsetHours = min(18, windowOffsetHours + 2)
                            app.touchUserInteraction()
                        } label: {
                            Image(systemName: "chevron.right")
                        }
                        .buttonStyle(GlzGlassIconButtonStyle(size: 44))
                    }

                    Button {
                        app.setGuideViewMode(app.guideViewMode == .grid ? .list : .grid)
                    } label: {
                        Label(
                            app.guideViewMode == .grid ? "List" : "Grid",
                            systemImage: app.guideViewMode == .grid ? "list.bullet" : "rectangle.split.3x3"
                        )
                    }
                    .buttonStyle(GlzGlassButtonStyle(compact: true))
                }
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)

            if !filteredChannels.isEmpty && app.epgMatchedCount == 0 && (app.guideError != nil || app.isSyncing) {
                HStack(spacing: 14) {
                    Image(systemName: app.isSyncing ? "arrow.triangle.2.circlepath" : "exclamationmark.triangle.fill")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(app.isSyncing ? GlzTheme.accent : GlzTheme.gold)
                    Text(app.isSyncing ? "Loading TV Guide listings…" : (app.guideError ?? "No EPG listings matched."))
                        .font(.system(size: 17, weight: .medium, design: .rounded))
                        .foregroundColor(.white.opacity(0.9))
                        .lineLimit(1)
                    Spacer()
                    if !app.isSyncing {
                        Button {
                            Task { await app.syncNow() }
                        } label: {
                            Label("Retry EPG", systemImage: "arrow.clockwise")
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))
                    }
                }
                .padding(.horizontal, 22)
                .padding(.vertical, 10)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .stroke(Color.white.opacity(0.14), lineWidth: 1)
                )
                .padding(.horizontal, GlzTheme.horizontalMargin)
            }

            if filteredChannels.isEmpty {
                Spacer()
                Text(app.guideError ?? "No channels in this category.")
                    .font(.system(size: 24, weight: .medium, design: .rounded))
                    .foregroundColor(GlzTheme.textSecondary)
                Spacer()
            } else if app.guideViewMode == .grid {
                horizontalTimeGrid
            } else {
                compactListGuide
            }
        }
        .padding(.top, 10)
        .onChange(of: focusedKey) { newKey in
            handleFocusChange(newKey)
        }
        .sheet(item: $scheduleChannel) { ch in
            ChannelScheduleSheet(channel: ch)
                .environmentObject(app)
        }
    }

    private func handleFocusChange(_ key: String?) {
        guard let key else { return }
        app.touchUserInteraction()
        if key.hasPrefix("ch:") {
            let cid = String(key.dropFirst(3))
            if let ch = filteredChannels.first(where: { $0.id == cid }) {
                previewedChannel = ch
                previewedProgramme = app.summary(for: ch)?.now
            }
        } else if key.hasPrefix("list:") {
            let cid = String(key.dropFirst(5))
            if let ch = filteredChannels.first(where: { $0.id == cid }) {
                previewedChannel = ch
                previewedProgramme = app.summary(for: ch)?.now
            }
        } else if key.hasPrefix("blk:") {
            let rest = String(key.dropFirst(4))
            if let sep = rest.range(of: "||") {
                let cid = String(rest[..<sep.lowerBound])
                let blkId = String(rest[sep.upperBound...])
                if let ch = filteredChannels.first(where: { $0.id == cid }) {
                    previewedChannel = ch
                    let blocks = projectChannelToTimeline(
                        channel: ch,
                        programmes: app.programmes(for: ch),
                        summary: app.summary(for: ch),
                        windowStart: gridWindowStart,
                        windowMinutes: 180
                    )
                    previewedProgramme = blocks.first(where: { $0.id == blkId })?.programme ?? app.summary(for: ch)?.now
                }
            }
        }
    }

    // MARK: - DirecTV-Style Horizontal Time-Grid

    private var horizontalTimeGrid: some View {
        let start = gridWindowStart
        let nowSec = Date().timeIntervalSince1970
        let slots = timelineSlots
        let slotWidth = timelineTrackWidth / CGFloat(max(1, slots.count))

        return VStack(spacing: 10) {
            // Sticky 30-Min Time Header Bar
            HStack(spacing: 14) {
                HStack(spacing: 8) {
                    Image(systemName: "clock.fill")
                        .font(.system(size: 15))
                        .foregroundColor(GlzTheme.accent)
                    Text(windowOffsetHours == 0 ? "ON NOW · 3H GRID" : "+\(windowOffsetHours)H SCHEDULE")
                        .font(.system(size: 15, weight: .heavy, design: .rounded))
                        .tracking(1.0)
                        .foregroundColor(.white.opacity(0.85))
                }
                .frame(width: channelColumnWidth, alignment: .leading)
                .padding(.leading, 18)

                HStack(spacing: 0) {
                    ForEach(Array(slots.enumerated()), id: \.offset) { idx, slotEpoch in
                        HStack(spacing: 6) {
                            if idx == 0 && windowOffsetHours == 0 {
                                Circle().fill(GlzTheme.liveRed).frame(width: 7, height: 7)
                            }
                            Text(formatClock(slotEpoch))
                                .font(.system(size: 16, weight: .bold, design: .monospaced))
                                .foregroundColor(idx == 0 && windowOffsetHours == 0 ? GlzTheme.accent : GlzTheme.textSecondary)
                            Spacer()
                        }
                        .frame(width: slotWidth, alignment: .leading)
                        .padding(.leading, 6)
                    }
                }
                .frame(width: timelineTrackWidth, alignment: .leading)
            }
            .padding(.vertical, 10)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Color.white.opacity(0.12), lineWidth: 1)
            )
            .padding(.horizontal, GlzTheme.horizontalMargin)

            ScrollView(.vertical, showsIndicators: false) {
                LazyVStack(spacing: 12) {
                    ForEach(filteredChannels) { ch in
                        gridChannelRow(ch, windowStart: start, nowSeconds: nowSec)
                    }
                }
                .padding(.horizontal, GlzTheme.horizontalMargin)
                .padding(.top, 6)
                .padding(.bottom, 64)
            }
            .safeScrollClipDisabled()
        }
    }

    private func gridChannelRow(_ ch: Channel, windowStart: Double, nowSeconds: Double) -> some View {
        let summary = app.summary(for: ch)
        let progs = app.programmes(for: ch)
        let blocks = projectChannelToTimeline(
            channel: ch,
            programmes: progs,
            summary: summary,
            windowStart: windowStart,
            windowMinutes: 180,
            nowSeconds: nowSeconds
        )
        let isCurrentlyPlaying = app.activeLiveChannel?.id == ch.id

        return HStack(spacing: 14) {
            // Fixed Left Channel Cell (clickable to tune directly)
            Button {
                app.watchChannel(ch)
            } label: {
                HStack(spacing: 12) {
                    Text(ch.number)
                        .font(.system(size: 20, weight: .bold, design: .monospaced))
                        .foregroundColor(isCurrentlyPlaying ? GlzTheme.liveRed : GlzTheme.accent)
                        .frame(width: 56, alignment: .trailing)

                    RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                        .frame(width: 58, height: 38)
                        .cornerRadius(7)

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            if isCurrentlyPlaying {
                                Circle().fill(GlzTheme.liveRed).frame(width: 7, height: 7)
                            }
                            Text(ch.title)
                                .font(.system(size: 18, weight: .bold, design: .rounded))
                                .foregroundColor(.white)
                                .lineLimit(1)
                        }
                        Text(ch.group)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(GlzTheme.textTertiary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                }
                .padding(.horizontal, 14)
                .frame(width: channelColumnWidth, height: 84)
            }
            .buttonStyle(GlzFocusRowStyle(accent: GlzTheme.accent, isActive: isCurrentlyPlaying, translucent: isLiveBackdropActive))
            .focused($focusedKey, equals: "ch:\(ch.id)")

            // Proportional Horizontal Programme Blocks
            HStack(spacing: 8) {
                ForEach(blocks) { block in
                    let badges = resolveEpgBadges(programme: block.programme, channel: ch, nowSeconds: nowSeconds)
                    let accent = GlzTheme.color(for: badges.bucket)
                    let blockWidth = max(130, timelineTrackWidth * CGFloat(block.widthFraction) - 8)
                    let isFuture = !block.isAiring && block.start > nowSeconds
                    let reminded = block.programme.map { app.isReminded(channel: ch, programme: $0) } ?? false

                    Button {
                        if let prog = block.programme, isFuture {
                            app.toggleReminder(channel: ch, programme: prog)
                        } else {
                            app.watchChannel(ch)
                        }
                    } label: {
                        VStack(alignment: .leading, spacing: 5) {
                            HStack(spacing: 6) {
                                Text(block.title)
                                    .font(.system(size: 18, weight: block.isAiring ? .bold : .semibold, design: .rounded))
                                    .foregroundColor(block.isFallback ? GlzTheme.textSecondary : .white)
                                    .lineLimit(1)
                                Spacer(minLength: 2)
                                if reminded {
                                    Image(systemName: "bell.fill")
                                        .font(.system(size: 14))
                                        .foregroundColor(GlzTheme.gold)
                                } else if badges.isLive && block.isAiring {
                                    EpgPillView(text: "LIVE", tint: GlzTheme.liveRed)
                                } else if badges.isNew {
                                    EpgPillView(text: "NEW", tint: GlzTheme.gold)
                                }
                            }

                            HStack(spacing: 8) {
                                Text("\(formatClock(block.start)) – \(formatClock(block.end))")
                                    .font(.system(size: 14, weight: .medium))
                                    .foregroundColor(GlzTheme.textTertiary)
                                    .lineLimit(1)
                                if !badges.quality.isEmpty && blockWidth > 220 {
                                    Text(badges.quality)
                                        .font(.system(size: 12, weight: .heavy, design: .rounded))
                                        .foregroundColor(accent)
                                }
                            }

                            if block.isAiring, let prog = block.programme {
                                ProgressView(value: prog.progress(at: nowSeconds))
                                    .tint(accent)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                        .frame(width: blockWidth, height: 84, alignment: .leading)
                    }
                    .buttonStyle(GlzFocusRowStyle(accent: accent, isActive: block.isAiring || reminded, translucent: isLiveBackdropActive))
                    .focused($focusedKey, equals: "blk:\(ch.id)||\(block.id)")
                    .onLongPressGesture {
                        scheduleChannel = ch
                        Task { await app.loadChannelSchedule(ch) }
                    }
                }
            }
            .frame(width: timelineTrackWidth, alignment: .leading)
        }
    }

    // MARK: - Compact Apple List Guide

    private var compactListGuide: some View {
        ScrollView(.vertical, showsIndicators: false) {
            LazyVStack(spacing: 14) {
                ForEach(filteredChannels) { ch in
                    guideChannelRow(ch)
                }
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.top, 8)
            .padding(.bottom, 64)
        }
        .safeScrollClipDisabled()
    }

    private func guideDetailBanner(channel: Channel, focusedProgramme: Programme?) -> some View {
        let summary = app.summary(for: channel)
        let prog = focusedProgramme ?? summary?.now
        let nowSec = Date().timeIntervalSince1970
        let isFuture = (prog?.start ?? 0) > nowSec
        let reminded = prog.map { app.isReminded(channel: channel, programme: $0) } ?? false
        let badges = resolveEpgBadges(programme: prog, channel: channel)
        let accent = GlzTheme.color(for: badges.bucket)
        let hasProgIcon = (prog?.icon?.isEmpty == false)
        let artworkURL = hasProgIcon ? prog?.icon : channel.logoUrl

        return HStack(spacing: 26) {
            ZStack {
                if hasProgIcon {
                    RemoteImageView(urlString: artworkURL, contentMode: .fill)
                } else {
                    LinearGradient(
                        colors: [accent.opacity(0.25), GlzTheme.surfaceElevated],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                    RemoteImageView(urlString: artworkURL, contentMode: .fit)
                        .padding(16)
                }
            }
            .frame(width: 236, height: 132)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(Color.white.opacity(0.18), lineWidth: 1)
            )

            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    Text("CH \(channel.number)  ·  \(channel.title)")
                        .font(.system(size: 18, weight: .bold, design: .rounded))
                        .foregroundColor(.white.opacity(0.9))
                    Text(badges.categoryLabel.uppercased())
                        .font(.system(size: 14, weight: .heavy, design: .rounded))
                        .tracking(0.8)
                        .foregroundColor(accent)
                    if isFuture, let p = prog {
                        EpgPillView(text: "UPCOMING · \(formatClock(p.start))", tint: GlzTheme.accent)
                    } else if badges.isLive {
                        EpgPillView(text: "LIVE", tint: GlzTheme.liveRed)
                    }
                    if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                    if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                }

                Text(prog?.title ?? "\(channel.title) — Live Broadcast")
                    .font(.system(size: 30, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Text((prog?.description.isEmpty == false) ? prog!.description : "Live HD broadcast stream on CH \(channel.number).")
                    .font(.system(size: 18, weight: .regular))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
            }

            Spacer(minLength: 14)

            VStack(alignment: .trailing, spacing: 10) {
                HStack(spacing: 10) {
                    if isFuture, let p = prog {
                        Button {
                            app.toggleReminder(channel: channel, programme: p)
                        } label: {
                            Label(reminded ? "Reminded" : "Remind Me", systemImage: reminded ? "bell.fill" : "bell")
                        }
                        .buttonStyle(GlzGlassButtonStyle(prominent: true, tint: reminded ? GlzTheme.gold : GlzTheme.accent, compact: true))
                    }

                    if app.liveStreamActive, let liveCh = app.activeLiveChannel, liveCh.id != channel.id {
                        Button {
                            app.returnToFullscreenLive()
                        } label: {
                            HStack(spacing: 7) {
                                Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                                Text("Return")
                            }
                        }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))
                    }

                    Button {
                        app.watchChannel(channel)
                    } label: {
                        Label("Watch Live", systemImage: "play.fill")
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: !isFuture, compact: true))
                }

                HStack(spacing: 10) {
                    Button {
                        app.toggleFavorite(channel)
                    } label: {
                        Label(
                            app.isFavorite(channel) ? "Favorited" : "Favorite",
                            systemImage: app.isFavorite(channel) ? "star.fill" : "star"
                        )
                    }
                    .buttonStyle(GlzGlassButtonStyle(compact: true))

                    Button {
                        scheduleChannel = channel
                        Task { await app.loadChannelSchedule(channel) }
                    } label: {
                        Label("24h Guide", systemImage: "calendar")
                    }
                    .buttonStyle(GlzGlassButtonStyle(compact: true))
                }
            }
        }
        .padding(.horizontal, 26)
        .padding(.vertical, 18)
        .background {
            ZStack(alignment: .leading) {
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(.ultraThinMaterial)
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(Color.black.opacity(isLiveBackdropActive ? 0.34 : 0.45))
                Rectangle()
                    .fill(accent)
                    .frame(width: 6)
            }
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .stroke(Color.white.opacity(0.16), lineWidth: 1)
        )
        .padding(.horizontal, GlzTheme.horizontalMargin)
        .animation(.easeOut(duration: 0.16), value: prog?.id ?? channel.id)
    }

    private func guideChannelRow(_ ch: Channel) -> some View {
        let summary = app.summary(for: ch)
        let nowProg = summary?.now
        let nextProg = summary?.next
        let badges = resolveEpgBadges(programme: nowProg, channel: ch)
        let accent = GlzTheme.color(for: badges.bucket)
        let isCurrentlyPlaying = app.activeLiveChannel?.id == ch.id

        return Button {
            app.watchChannel(ch)
        } label: {
            HStack(spacing: 22) {
                HStack(spacing: 14) {
                    Text(ch.number)
                        .font(.system(size: 22, weight: .bold, design: .monospaced))
                        .foregroundColor(accent)
                        .frame(width: 64, alignment: .trailing)

                    RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                        .frame(width: 72, height: 44)
                        .cornerRadius(8)

                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 7) {
                            if isCurrentlyPlaying {
                                Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                            }
                            Text(ch.title)
                                .font(.system(size: 21, weight: .bold, design: .rounded))
                                .foregroundColor(.white)
                                .lineLimit(1)
                        }
                        Text(ch.group)
                            .font(.system(size: 15, weight: .medium))
                            .foregroundColor(GlzTheme.textTertiary)
                            .lineLimit(1)
                    }
                    .frame(width: 248, alignment: .leading)
                }

                VStack(alignment: .leading, spacing: 7) {
                    HStack(spacing: 8) {
                        Text(nowProg?.title ?? "Live Broadcast")
                            .font(.system(size: 21, weight: .semibold, design: .rounded))
                            .foregroundColor(.white)
                            .lineLimit(1)
                        if badges.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                        if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                        if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                    }
                    if let nowProg {
                        HStack(spacing: 12) {
                            ProgressView(value: nowProg.progress())
                                .tint(accent)
                                .frame(maxWidth: 360)
                            Text("\(formatClock(nowProg.start)) – \(formatClock(nowProg.end))")
                                .font(.system(size: 15, weight: .medium))
                                .foregroundColor(GlzTheme.textTertiary)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                if let nextProg {
                    VStack(alignment: .trailing, spacing: 3) {
                        Text("UP NEXT · \(formatClock(nextProg.start))")
                            .font(.system(size: 14, weight: .bold, design: .rounded))
                            .foregroundColor(GlzTheme.textTertiary)
                        Text(nextProg.title)
                            .font(.system(size: 18, weight: .medium, design: .rounded))
                            .foregroundColor(.white.opacity(0.86))
                            .lineLimit(1)
                    }
                    .frame(width: 300, alignment: .trailing)
                }
            }
            .padding(.horizontal, 22)
            .padding(.vertical, 18)
        }
        .buttonStyle(GlzFocusRowStyle(accent: accent, isActive: isCurrentlyPlaying, translucent: isLiveBackdropActive))
        .focused($focusedKey, equals: "list:\(ch.id)")
        .onLongPressGesture {
            scheduleChannel = ch
            Task { await app.loadChannelSchedule(ch) }
        }
    }

    private func formatClock(_ epochSeconds: Double) -> String {
        let df = DateFormatter()
        df.timeStyle = .short
        return df.string(from: Date(timeIntervalSince1970: epochSeconds))
    }
}

struct ChannelScheduleSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss
    let channel: Channel

    var body: some View {
        ZStack {
            GlzTheme.bg.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 26) {
                HStack {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("CH \(channel.number)  ·  \(channel.group.uppercased())")
                            .font(.system(size: 17, weight: .bold, design: .rounded))
                            .tracking(1.2)
                            .foregroundColor(GlzTheme.accent)
                        Text("\(channel.title) — 24-Hour Guide")
                            .font(.system(size: 38, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                    }
                    Spacer()
                    Button {
                        dismiss()
                        app.watchChannel(channel)
                    } label: {
                        Label("Watch Live", systemImage: "play.fill")
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))

                    Button("Close") { dismiss() }
                        .buttonStyle(GlzGlassButtonStyle(compact: true))
                }

                if app.selectedChannelSchedule.isEmpty {
                    Spacer()
                    Text("No upcoming schedule data available for this channel.")
                        .font(.system(size: 24, weight: .medium, design: .rounded))
                        .foregroundColor(GlzTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                    Spacer()
                } else {
                    ScrollView(.vertical, showsIndicators: false) {
                        LazyVStack(spacing: 14) {
                            ForEach(app.selectedChannelSchedule) { prog in
                                let badges = resolveEpgBadges(programme: prog, channel: channel)
                                let accent = GlzTheme.color(for: badges.bucket)
                                let upcoming = prog.start > Date().timeIntervalSince1970
                                let reminded = app.isReminded(channel: channel, programme: prog)

                                Button {
                                    if upcoming {
                                        app.toggleReminder(channel: channel, programme: prog)
                                    } else {
                                        dismiss()
                                        app.watchChannel(channel)
                                    }
                                } label: {
                                    HStack(spacing: 22) {
                                        Text(formatTime(prog.start))
                                            .font(.system(size: 20, weight: .bold, design: .monospaced))
                                            .foregroundColor(accent)
                                            .frame(width: 120, alignment: .leading)

                                        VStack(alignment: .leading, spacing: 5) {
                                            HStack(spacing: 8) {
                                                Text(prog.title)
                                                    .font(.system(size: 22, weight: .bold, design: .rounded))
                                                    .foregroundColor(.white)
                                                if badges.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                                                if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                                            }
                                            if !prog.description.isEmpty {
                                                Text(prog.description)
                                                    .font(.system(size: 17))
                                                    .foregroundColor(GlzTheme.textSecondary)
                                                    .lineLimit(2)
                                            }
                                        }

                                        Spacer()

                                        if upcoming {
                                            Label(reminded ? "Reminded" : "Remind Me", systemImage: reminded ? "bell.fill" : "bell")
                                                .font(.system(size: 18, weight: .semibold, design: .rounded))
                                                .foregroundColor(reminded ? GlzTheme.gold : .white)
                                                .padding(.horizontal, 16)
                                                .padding(.vertical, 8)
                                                .background(Color.white.opacity(0.12), in: Capsule())
                                        }
                                    }
                                    .padding(.horizontal, 24)
                                    .padding(.vertical, 18)
                                }
                                .buttonStyle(GlzFocusRowStyle(accent: accent, isActive: reminded, translucent: false))
                            }
                        }
                        .padding(.vertical, 10)
                    }
                    .safeScrollClipDisabled()
                }
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.vertical, 48)
        }
    }

    private func formatTime(_ sec: Double) -> String {
        let df = DateFormatter()
        df.timeStyle = .short
        return df.string(from: Date(timeIntervalSince1970: sec))
    }
}
