import SwiftUI
import GlzTVCore

// MARK: - Live Sports View

struct SportsView: View {
    @EnvironmentObject var app: AppState
    @State private var selectedLeague: String = "ALL"

    private let leagues = ["ALL", "LIVE", "NBA", "NFL", "MLB", "NHL"]

    private var filteredGames: [SportsGame] {
        app.sportsGames.filter { game in
            if selectedLeague == "ALL" { return true }
            if selectedLeague == "LIVE" { return game.isLive }
            return game.league == selectedLeague
        }
    }

    private let columns = [
        GridItem(.flexible(), spacing: 32),
        GridItem(.flexible(), spacing: 32)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 26) {
            HStack(spacing: 14) {
                ForEach(leagues, id: \.self) { league in
                    Button(league) { selectedLeague = league }
                        .buttonStyle(GlzFilterPillStyle(isSelected: selectedLeague == league))
                }
                Spacer()
                Button {
                    Task { await app.refreshSports() }
                } label: {
                    Label("Refresh Scores", systemImage: "arrow.clockwise")
                }
                .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.top, 16)

            if filteredGames.isEmpty {
                Spacer()
                Text("No games scheduled right now.")
                    .font(.system(size: 24, weight: .medium, design: .rounded))
                    .foregroundColor(GlzTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVGrid(columns: columns, spacing: 30) {
                        ForEach(filteredGames) { game in
                            let directCh = findDirectChannelForGame(game: game, channels: app.channels)
                            Button {
                                if let directCh {
                                    app.watchChannel(directCh)
                                } else {
                                    app.showToast("No direct channel matched for \(game.broadcast.isEmpty ? game.league : game.broadcast)")
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 16) {
                                    HStack {
                                        EpgPillView(text: game.league, tint: GlzTheme.emerald)
                                        if game.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                                        Spacer()
                                        Text(game.statusText)
                                            .font(.system(size: 18, weight: .bold, design: .rounded))
                                            .foregroundColor(game.isLive ? GlzTheme.liveRed : GlzTheme.textSecondary)
                                    }

                                    teamRow(game.away)
                                    teamRow(game.home)

                                    Divider().background(Color.white.opacity(0.10))

                                    HStack {
                                        Text(directCh != nil ? "▶ Watch on \(directCh!.title)" : (game.broadcast.isEmpty ? "Live Scoreboard" : "Broadcast: \(game.broadcast)"))
                                            .font(.system(size: 17, weight: .semibold, design: .rounded))
                                            .foregroundColor(directCh != nil ? GlzTheme.accent : GlzTheme.textTertiary)
                                        Spacer()
                                    }
                                }
                                .padding(26)
                                .background(
                                    ZStack {
                                        GlzTheme.surface
                                        if game.isLive {
                                            GlzTheme.emerald.opacity(0.06)
                                        }
                                    }
                                )
                            }
                            .buttonStyle(GlzFocusCardStyle(cornerRadius: 20, scaleAmount: 1.04))
                        }
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.vertical, 16)
                    .padding(.bottom, 56)
                }
                .safeScrollClipDisabled()
            }
        }
    }

    private func teamRow(_ team: SportsTeam) -> some View {
        HStack(spacing: 14) {
            RemoteImageView(urlString: team.logoUrl, contentMode: .fit)
                .frame(width: 42, height: 42)
            VStack(alignment: .leading, spacing: 2) {
                Text(team.name)
                    .font(.system(size: 23, weight: .bold, design: .rounded))
                    .foregroundColor(.white)
                if !team.record.isEmpty {
                    Text(team.record)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(GlzTheme.textTertiary)
                }
            }
            Spacer()
            Text(team.score.isEmpty ? "—" : team.score)
                .font(.system(size: 30, weight: .heavy, design: .monospaced))
                .foregroundColor(.white)
        }
    }
}

// MARK: - Live Radio View

struct RadioView: View {
    @EnvironmentObject var app: AppState

    private let columns = [
        GridItem(.flexible(), spacing: 28),
        GridItem(.flexible(), spacing: 28),
        GridItem(.flexible(), spacing: 28)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 28) {
            if let station = app.activeRadioStation {
                HStack(spacing: 24) {
                    RemoteImageView(urlString: station.logoUrl, contentMode: .fit)
                        .frame(width: 82, height: 82)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    VStack(alignment: .leading, spacing: 5) {
                        Text(app.isRadioPlaying ? "NOW PLAYING RADIO" : "PAUSED")
                            .font(.system(size: 15, weight: .heavy, design: .rounded))
                            .tracking(1.2)
                            .foregroundColor(GlzTheme.accent)
                        Text(station.name)
                            .font(.system(size: 30, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                        Text(station.genre)
                            .font(.system(size: 18, weight: .medium))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    Spacer()
                    Button(app.isRadioPlaying ? "Pause" : "Resume") {
                        app.toggleRadioPlayPause()
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: true, compact: true))

                    Button("Stop") {
                        app.stopRadio()
                    }
                    .buttonStyle(GlzGlassButtonStyle(compact: true))
                }
                .padding(26)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(GlzTheme.accent.opacity(0.4), lineWidth: 1.5))
                .padding(.horizontal, GlzTheme.horizontalMargin)
                .padding(.top, 16)
            }

            if app.radioStations.isEmpty {
                Spacer()
                Text("No radio stations configured in GLZ Hub.")
                    .font(.system(size: 24, weight: .medium, design: .rounded))
                    .foregroundColor(GlzTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVGrid(columns: columns, spacing: 28) {
                        ForEach(app.radioStations) { st in
                            let active = app.activeRadioStation?.id == st.id && app.isRadioPlaying
                            Button {
                                app.playRadio(st)
                            } label: {
                                HStack(spacing: 18) {
                                    RemoteImageView(urlString: st.logoUrl, contentMode: .fit)
                                        .frame(width: 72, height: 72)
                                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                                    VStack(alignment: .leading, spacing: 5) {
                                        Text(st.name)
                                            .font(.system(size: 22, weight: .bold, design: .rounded))
                                            .foregroundColor(.white)
                                            .lineLimit(1)
                                        Text(active ? "Playing Live" : st.genre)
                                            .font(.system(size: 16, weight: .medium))
                                            .foregroundColor(active ? GlzTheme.accent : GlzTheme.textSecondary)
                                    }
                                    Spacer()
                                }
                                .padding(22)
                                .background(
                                    ZStack {
                                        GlzTheme.surface
                                        if active { GlzTheme.accent.opacity(0.14) }
                                    }
                                )
                            }
                            .buttonStyle(GlzFocusCardStyle(cornerRadius: 18, scaleAmount: 1.05))
                        }
                    }
                    .padding(.horizontal, GlzTheme.horizontalMargin)
                    .padding(.vertical, 24)
                    .padding(.bottom, 56)
                }
                .safeScrollClipDisabled()
            }
        }
    }
}

// MARK: - Apple Weather-Inspired Local Weather View

struct WeatherView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                if let w = app.weather {
                    HStack(spacing: 48) {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(w.location.uppercased())
                                .font(.system(size: 20, weight: .heavy, design: .rounded))
                                .tracking(2.0)
                                .foregroundColor(GlzTheme.accent)
                            Text("\(w.tempF)°")
                                .font(.system(size: 112, weight: .thin, design: .rounded))
                                .foregroundColor(.white)
                            Text(weatherConditionText(w.code))
                                .font(.system(size: 28, weight: .medium, design: .rounded))
                                .foregroundColor(GlzTheme.textSecondary)
                        }
                        Spacer()
                        HStack(spacing: 24) {
                            metricCard("Feels Like", "\(w.feelsLikeF)°", icon: "thermometer.medium")
                            metricCard("Humidity", "\(w.humidity)%", icon: "humidity.fill")
                            metricCard("Wind", "\(w.windMph) mph", icon: "wind")
                        }
                    }
                    .padding(42)
                    .background(
                        LinearGradient(
                            colors: [Color(hex: "#0C2D57").opacity(0.78), GlzTheme.surface.opacity(0.92)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        in: RoundedRectangle(cornerRadius: 28, style: .continuous)
                    )
                    .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))

                    GlzSectionHeader(title: "5-Day Forecast", subtitle: "Open-Meteo")

                    HStack(spacing: 24) {
                        ForEach(w.forecast) { day in
                            VStack(spacing: 14) {
                                Text(day.dayLabel)
                                    .font(.system(size: 20, weight: .bold, design: .rounded))
                                    .foregroundColor(GlzTheme.accent)
                                Image(systemName: weatherSymbol(day.code))
                                    .font(.system(size: 38))
                                    .foregroundColor(.white)
                                Text(weatherConditionText(day.code))
                                    .font(.system(size: 16, weight: .medium))
                                    .foregroundColor(GlzTheme.textSecondary)
                                    .lineLimit(1)
                                Text("\(day.highF)°  /  \(day.lowF)°")
                                    .font(.system(size: 24, weight: .bold, design: .rounded))
                                    .foregroundColor(.white)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 28)
                            .padding(.horizontal, 18)
                            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(Color.white.opacity(0.12), lineWidth: 1))
                        }
                    }
                } else {
                    Text("Loading local weather for \(app.weatherLocation)…")
                        .font(.system(size: 26, weight: .medium, design: .rounded))
                        .foregroundColor(GlzTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 140)
                }
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.vertical, 32)
        }
    }

    private func metricCard(_ label: String, _ value: String, icon: String) -> some View {
        VStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 24))
                .foregroundColor(GlzTheme.accent)
            Text(label)
                .font(.system(size: 16, weight: .medium))
                .foregroundColor(GlzTheme.textSecondary)
            Text(value)
                .font(.system(size: 32, weight: .bold, design: .rounded))
                .foregroundColor(.white)
        }
        .frame(width: 175)
        .padding(.vertical, 24)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))
    }

    private func weatherSymbol(_ code: Int) -> String {
        switch code {
        case 0: return "sun.max.fill"
        case 1, 2: return "cloud.sun.fill"
        case 3: return "cloud.fill"
        case 45, 48: return "cloud.fog.fill"
        case 51...67, 80...82: return "cloud.rain.fill"
        case 71...77, 85...86: return "cloud.snow.fill"
        case 95...99: return "cloud.bolt.rain.fill"
        default: return "cloud.sun.fill"
        }
    }

    private func weatherConditionText(_ code: Int) -> String {
        switch code {
        case 0: return "Clear"
        case 1, 2: return "Partly Cloudy"
        case 3: return "Overcast"
        case 45, 48: return "Fog"
        case 51...67, 80...82: return "Rain"
        case 71...77, 85...86: return "Snow"
        case 95...99: return "Storms"
        default: return "Fair"
        }
    }
}

// MARK: - Apple tvOS Grouped Settings View

struct SettingsView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 32) {
                GlzSectionHeader(title: "Settings", subtitle: "Apple TV  ·  v\(AppState.appVersion)")

                VStack(spacing: 0) {
                    settingRow("Device Name", value: app.deviceName)
                    Divider().background(Color.white.opacity(0.08))
                    settingRow("Live Channels", value: "\(app.channels.count)")
                    Divider().background(Color.white.opacity(0.08))
                    settingRow("EPG Guide", value: epgStatusText)
                    Divider().background(Color.white.opacity(0.08))
                    settingRow("Movies & Series", value: "\(app.movies.count)")
                    Divider().background(Color.white.opacity(0.08))
                    settingRow("Cloud Favorites", value: "\(app.syncState.favorites.count)")
                    Divider().background(Color.white.opacity(0.08))
                    settingRow("Active Reminders", value: "\(app.syncState.reminders.count)")
                }
                .padding(.horizontal, 32)
                .padding(.vertical, 12)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))

                HStack(spacing: 22) {
                    Button {
                        Task { await app.syncNow() }
                    } label: {
                        Label(app.isSyncing ? "Syncing…" : "Sync Playlist, EPG & Cloud", systemImage: "arrow.triangle.2.circlepath")
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: true))
                    .disabled(app.isSyncing)

                    Button {
                        app.toggleCaptions()
                    } label: {
                        Label(app.captionsEnabled ? "Captions: ON" : "Captions: OFF", systemImage: "captions.bubble")
                    }
                    .buttonStyle(GlzGlassButtonStyle())

                    Button {
                        app.unpairDevice()
                    } label: {
                        Label("Unpair Apple TV", systemImage: "link.badge.minus")
                    }
                    .buttonStyle(GlzGlassButtonStyle(prominent: true, tint: GlzTheme.liveRed))
                }
                .padding(.top, 6)
            }
            .padding(.horizontal, GlzTheme.horizontalMargin)
            .padding(.vertical, 32)
        }
    }

    private var epgStatusText: String {
        if app.epgMatchedCount > 0 {
            return "\(app.epgMatchedCount) / \(app.channels.count) matched"
        }
        if let err = app.guideError, !err.isEmpty {
            return "0 matched (\(err))"
        }
        return app.channels.isEmpty ? "No playlist" : "0 / \(app.channels.count) matched"
    }

    private func settingRow(_ label: String, value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 22, weight: .medium, design: .rounded))
                .foregroundColor(GlzTheme.textSecondary)
            Spacer()
            Text(value)
                .font(.system(size: 22, weight: .bold, design: .rounded))
                .foregroundColor(.white)
                .lineLimit(1)
        }
        .padding(.vertical, 18)
    }
}
