import SwiftUI
import GlzTVCore

struct GuideView: View {
    @EnvironmentObject var app: AppState
    let isLiveBackdropActive: Bool

    @State private var selectedCategory: String = "ALL"
    @State private var previewedChannel: Channel?
    @State private var scheduleChannel: Channel?
    @FocusState private var focusedRowId: String?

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

    var body: some View {
        VStack(spacing: 22) {
            if let ch = bannerChannel {
                guideDetailBanner(channel: ch)
            }

            // Apple Glass Category Filter Pills
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 14) {
                    ForEach(categories, id: \.self) { cat in
                        let label = cat == "ALL"
                            ? "All (\(app.channels.count))"
                            : (cat == "FAVORITES" ? "★ Favorites (\(app.syncState.favorites.count))" : cat)
                        Button(label) {
                            selectedCategory = cat
                        }
                        .buttonStyle(GlzFilterPillStyle(isSelected: selectedCategory == cat))
                    }
                }
                .padding(.horizontal, GlzTheme.horizontalMargin)
                .padding(.vertical, 8)
            }
            .safeScrollClipDisabled()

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
            } else {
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
        }
        .padding(.top, 12)
        .onChange(of: focusedRowId) { newId in
            if let newId, let match = filteredChannels.first(where: { $0.id == newId }) {
                previewedChannel = match
            }
        }
        .sheet(item: $scheduleChannel) { ch in
            ChannelScheduleSheet(channel: ch)
                .environmentObject(app)
        }
    }

    private func guideDetailBanner(channel: Channel) -> some View {
        let summary = app.summary(for: channel)
        let prog = summary?.now
        let badges = resolveEpgBadges(programme: prog, channel: channel)
        let accent = GlzTheme.color(for: badges.bucket)
        let hasProgIcon = (prog?.icon?.isEmpty == false)
        let artworkURL = hasProgIcon ? prog?.icon : channel.logoUrl

        return HStack(spacing: 28) {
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
                        .padding(18)
                }
            }
            .frame(width: 248, height: 140)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(Color.white.opacity(0.18), lineWidth: 1)
            )

            VStack(alignment: .leading, spacing: 9) {
                HStack(spacing: 10) {
                    Text("CH \(channel.number)  ·  \(channel.title)")
                        .font(.system(size: 19, weight: .bold, design: .rounded))
                        .foregroundColor(.white.opacity(0.9))
                    Text(badges.categoryLabel.uppercased())
                        .font(.system(size: 15, weight: .heavy, design: .rounded))
                        .tracking(0.8)
                        .foregroundColor(accent)
                    if badges.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                    if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                    if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                }

                Text(prog?.title ?? "\(channel.title) — Live Broadcast")
                    .font(.system(size: 32, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Text((prog?.description.isEmpty == false) ? prog!.description : "Live HD broadcast stream on CH \(channel.number).")
                    .font(.system(size: 19, weight: .regular))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
            }

            Spacer(minLength: 16)

            VStack(alignment: .trailing, spacing: 12) {
                HStack(spacing: 12) {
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
                    .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))
                }

                HStack(spacing: 12) {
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
                        Label("Schedule", systemImage: "calendar")
                    }
                    .buttonStyle(GlzGlassButtonStyle(compact: true))
                }
            }
        }
        .padding(.horizontal, 28)
        .padding(.vertical, 22)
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
        .animation(.easeOut(duration: 0.18), value: channel.id)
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

                // Current Program + Progress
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

                // Up Next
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
        .focused($focusedRowId, equals: ch.id)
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
