import SwiftUI
import GlzTVCore

struct GuideView: View {
    @EnvironmentObject var app: AppState
    let isLiveBackdropActive: Bool

    @State private var selectedCategory: String = "ALL"
    @State private var focusedChannel: Channel?
    @State private var scheduleChannel: Channel?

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

    private var activeBannerChannel: Channel? {
        focusedChannel ?? app.activeLiveChannel ?? filteredChannels.first
    }

    var body: some View {
        VStack(spacing: 18) {
            if let ch = activeBannerChannel {
                guideDetailBanner(channel: ch)
            }

            // Category Filter Strip
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 14) {
                    ForEach(categories, id: \.self) { cat in
                        let label = cat == "ALL" ? "All (\(app.channels.count))" : (cat == "FAVORITES" ? "★ Favorites (\(app.syncState.favorites.count))" : cat)
                        Button {
                            selectedCategory = cat
                        } label: {
                            Text(label)
                                .font(.system(size: 19, weight: selectedCategory == cat ? .bold : .medium))
                                .foregroundColor(selectedCategory == cat ? .white : GlzTheme.textSecondary)
                                .padding(.horizontal, 18)
                                .padding(.vertical, 9)
                                .background(selectedCategory == cat ? GlzTheme.accent.opacity(0.28) : GlzTheme.surface.opacity(0.72))
                                .overlay(Capsule().stroke(selectedCategory == cat ? GlzTheme.accent : Color.white.opacity(0.14), lineWidth: 1.5))
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 54)
            }

            if filteredChannels.isEmpty {
                Spacer()
                Text(app.guideError ?? "No channels available in this category.")
                    .font(.system(size: 24))
                    .foregroundColor(GlzTheme.textSecondary)
                Spacer()
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVStack(spacing: 12) {
                        ForEach(filteredChannels) { ch in
                            guideChannelRow(ch)
                        }
                    }
                    .padding(.horizontal, 54)
                    .padding(.bottom, 40)
                }
            }
        }
        .padding(.top, 16)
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
        let artworkURL = (prog?.icon?.isEmpty == false) ? prog?.icon : channel.logoUrl

        return HStack(spacing: 24) {
            RemoteImageView(urlString: artworkURL, contentMode: (prog?.icon?.isEmpty == false) ? .fill : .fit)
                .frame(width: 210, height: 118)
                .background(GlzTheme.surfaceElevated)
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(accent.opacity(0.6), lineWidth: 1.5))

            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    Text("CH \(channel.number) · \(channel.title)")
                        .font(.system(size: 19, weight: .bold))
                        .foregroundColor(.white)
                    Text(badges.categoryLabel)
                        .font(.system(size: 17, weight: .heavy))
                        .foregroundColor(accent)
                    if badges.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                    if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                    if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                }

                Text(prog?.title ?? "\(channel.title) — Live Broadcast")
                    .font(.system(size: 28, weight: .black))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Text((prog?.description.isEmpty == false) ? prog!.description : "Live HD broadcast on CH \(channel.number).")
                    .font(.system(size: 18))
                    .foregroundColor(GlzTheme.textSecondary)
                    .lineLimit(2)
            }

            Spacer()

            VStack(spacing: 10) {
                Button("▶ Watch Live") {
                    app.watchChannel(channel)
                }
                .buttonStyle(.borderedProminent)

                HStack(spacing: 10) {
                    Button(app.isFavorite(channel) ? "★ Fav" : "☆ Fav") {
                        app.toggleFavorite(channel)
                    }
                    .buttonStyle(.bordered)

                    Button("24h Guide") {
                        scheduleChannel = channel
                        Task { await app.loadChannelSchedule(channel) }
                    }
                    .buttonStyle(.bordered)
                }
            }
        }
        .padding(22)
        .background(GlzTheme.surface.opacity(isLiveBackdropActive ? 0.80 : 0.94))
        .cornerRadius(18)
        .overlay(
            HStack(spacing: 0) {
                Rectangle().fill(accent).frame(width: 6)
                Spacer()
            }
            .clipShape(RoundedRectangle(cornerRadius: 18))
        )
        .padding(.horizontal, 54)
    }

    private func guideChannelRow(_ ch: Channel) -> some View {
        let summary = app.summary(for: ch)
        let nowProg = summary?.now
        let nextProg = summary?.next
        let badges = resolveEpgBadges(programme: nowProg, channel: ch)
        let accent = GlzTheme.color(for: badges.bucket)
        let isCurrentlyPlaying = app.activeLiveChannel?.id == ch.id

        return Button {
            focusedChannel = ch
            app.watchChannel(ch)
        } label: {
            HStack(spacing: 20) {
                // Channel Number + Logo
                HStack(spacing: 12) {
                    Text(ch.number)
                        .font(.system(size: 22, weight: .black, design: .monospaced))
                        .foregroundColor(accent)
                        .frame(width: 64, alignment: .trailing)

                    RemoteImageView(urlString: ch.logoUrl, contentMode: .fit)
                        .frame(width: 66, height: 42)
                        .cornerRadius(6)

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            if isCurrentlyPlaying {
                                Circle().fill(GlzTheme.liveRed).frame(width: 8, height: 8)
                            }
                            Text(ch.title)
                                .font(.system(size: 21, weight: .bold))
                                .foregroundColor(.white)
                                .lineLimit(1)
                        }
                        Text(ch.group)
                            .font(.system(size: 15))
                            .foregroundColor(GlzTheme.textSecondary)
                            .lineLimit(1)
                    }
                    .frame(width: 240, alignment: .leading)
                }

                // On Now Cell
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 8) {
                        Text(nowProg?.title ?? "Live Broadcast")
                            .font(.system(size: 21, weight: .bold))
                            .foregroundColor(.white)
                            .lineLimit(1)
                        if badges.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                        if badges.isNew { EpgPillView(text: "NEW", tint: GlzTheme.gold) }
                        if !badges.quality.isEmpty { EpgPillView(text: badges.quality, tint: GlzTheme.accent) }
                    }
                    if let nowProg {
                        ProgressView(value: nowProg.progress())
                            .tint(accent)
                            .frame(maxWidth: 420)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                // Up Next Preview
                if let nextProg {
                    VStack(alignment: .trailing, spacing: 3) {
                        Text("UP NEXT · \(formatClock(nextProg.start))")
                            .font(.system(size: 14, weight: .heavy))
                            .foregroundColor(GlzTheme.textSecondary)
                        Text(nextProg.title)
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(.white.opacity(0.9))
                            .lineLimit(1)
                    }
                    .frame(width: 300, alignment: .trailing)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
            .background(
                ZStack(alignment: .leading) {
                    GlzTheme.surface.opacity(isLiveBackdropActive ? 0.72 : 0.90)
                    accent.opacity(isCurrentlyPlaying ? 0.18 : 0.08)
                    Rectangle().fill(accent).frame(width: 5)
                }
            )
            .cornerRadius(14)
            .overlay(
                RoundedRectangle(cornerRadius: 14)
                    .stroke(isCurrentlyPlaying ? accent : Color.white.opacity(0.08), lineWidth: isCurrentlyPlaying ? 2 : 1)
            )
        }
        .buttonStyle(.plain)
        .onLongPressGesture {
            focusedChannel = ch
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
        VStack(alignment: .leading, spacing: 20) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text("CH \(channel.number) · \(channel.group)")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(GlzTheme.accent)
                    Text("\(channel.title) — 24-Hour Schedule")
                        .font(.system(size: 34, weight: .black))
                        .foregroundColor(.white)
                }
                Spacer()
                Button("▶ Watch Live") {
                    dismiss()
                    app.watchChannel(channel)
                }
                .buttonStyle(.borderedProminent)
                Button("Close") { dismiss() }
                    .buttonStyle(.bordered)
            }

            if app.selectedChannelSchedule.isEmpty {
                Spacer()
                Text("No upcoming schedule data available for this channel.")
                    .font(.system(size: 22))
                    .foregroundColor(GlzTheme.textSecondary)
                Spacer()
            } else {
                ScrollView(.vertical) {
                    LazyVStack(spacing: 12) {
                        ForEach(app.selectedChannelSchedule) { prog in
                            let badges = resolveEpgBadges(programme: prog, channel: channel)
                            let upcoming = prog.start > Date().timeIntervalSince1970
                            let reminded = app.isReminded(channel: channel, programme: prog)
                            HStack(spacing: 18) {
                                Text(formatTime(prog.start))
                                    .font(.system(size: 20, weight: .bold, design: .monospaced))
                                    .foregroundColor(GlzTheme.color(for: badges.bucket))
                                    .frame(width: 120, alignment: .leading)

                                VStack(alignment: .leading, spacing: 4) {
                                    HStack(spacing: 8) {
                                        Text(prog.title)
                                            .font(.system(size: 22, weight: .bold))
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
                                    Button(reminded ? "🔔 Reminded" : "🔔 Remind Me") {
                                        app.toggleReminder(channel: channel, programme: prog)
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }
                            .padding(18)
                            .background(GlzTheme.surface)
                            .cornerRadius(12)
                        }
                    }
                }
            }
        }
        .padding(48)
        .background(GlzTheme.bg.ignoresSafeArea())
    }

    private func formatTime(_ sec: Double) -> String {
        let df = DateFormatter()
        df.timeStyle = .short
        return df.string(from: Date(timeIntervalSince1970: sec))
    }
}
