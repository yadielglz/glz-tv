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
        GridItem(.flexible(), spacing: 24),
        GridItem(.flexible(), spacing: 24)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 22) {
            HStack(spacing: 14) {
                ForEach(leagues, id: \.self) { league in
                    Button(league) { selectedLeague = league }
                        .buttonStyle(.bordered)
                        .tint(selectedLeague == league ? GlzTheme.accent : .gray)
                }
                Spacer()
                Button("Refresh Scores") {
                    Task { await app.refreshSports() }
                }
                .buttonStyle(.borderedProminent)
            }
            .padding(.horizontal, 54)
            .padding(.top, 20)

            if filteredGames.isEmpty {
                Spacer()
                Text("No games scheduled right now.")
                    .font(.system(size: 24))
                    .foregroundColor(GlzTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVGrid(columns: columns, spacing: 24) {
                        ForEach(filteredGames) { game in
                            let directCh = findDirectChannelForGame(game: game, channels: app.channels)
                            Button {
                                if let directCh {
                                    app.watchChannel(directCh)
                                } else {
                                    app.showToast("No direct channel matched for \(game.broadcast.isEmpty ? game.league : game.broadcast)")
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 14) {
                                    HStack {
                                        EpgPillView(text: game.league, tint: GlzTheme.emerald)
                                        if game.isLive { EpgPillView(text: "LIVE", tint: GlzTheme.liveRed) }
                                        Spacer()
                                        Text(game.statusText)
                                            .font(.system(size: 18, weight: .bold))
                                            .foregroundColor(game.isLive ? GlzTheme.liveRed : GlzTheme.textSecondary)
                                    }

                                    teamRow(game.away)
                                    teamRow(game.home)

                                    HStack {
                                        Text(directCh != nil ? "▶ Watch on \(directCh!.title)" : (game.broadcast.isEmpty ? "Live Scoreboard" : "TV: \(game.broadcast)"))
                                            .font(.system(size: 16, weight: .semibold))
                                            .foregroundColor(directCh != nil ? GlzTheme.accent : GlzTheme.textSecondary)
                                        Spacer()
                                    }
                                }
                                .padding(22)
                                .background(GlzTheme.surface)
                                .cornerRadius(16)
                                .overlay(RoundedRectangle(cornerRadius: 16).stroke(game.isLive ? GlzTheme.emerald.opacity(0.6) : Color.white.opacity(0.1), lineWidth: 1.5))
                            }
                            .buttonStyle(.card)
                        }
                    }
                    .padding(.horizontal, 54)
                    .padding(.bottom, 40)
                }
            }
        }
    }

    private func teamRow(_ team: SportsTeam) -> some View {
        HStack(spacing: 12) {
            RemoteImageView(urlString: team.logoUrl, contentMode: .fit)
                .frame(width: 38, height: 38)
            Text(team.name)
                .font(.system(size: 22, weight: .bold))
                .foregroundColor(.white)
            if !team.record.isEmpty {
                Text(team.record)
                    .font(.system(size: 16))
                    .foregroundColor(GlzTheme.textSecondary)
            }
            Spacer()
            Text(team.score.isEmpty ? "—" : team.score)
                .font(.system(size: 28, weight: .black, design: .monospaced))
                .foregroundColor(.white)
        }
    }
}

// MARK: - Live Radio View

struct RadioView: View {
    @EnvironmentObject var app: AppState

    private let columns = [
        GridItem(.flexible(), spacing: 24),
        GridItem(.flexible(), spacing: 24),
        GridItem(.flexible(), spacing: 24)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            if let station = app.activeRadioStation {
                HStack(spacing: 20) {
                    RemoteImageView(urlString: station.logoUrl, contentMode: .fit)
                        .frame(width: 72, height: 72)
                        .cornerRadius(12)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(app.isRadioPlaying ? "● NOW PLAYING RADIO" : "PAUSED")
                            .font(.system(size: 15, weight: .heavy))
                            .foregroundColor(GlzTheme.accent)
                        Text(station.name)
                            .font(.system(size: 28, weight: .black))
                            .foregroundColor(.white)
                        Text(station.genre)
                            .font(.system(size: 18))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    Spacer()
                    Button(app.isRadioPlaying ? "Pause" : "Resume") {
                        app.toggleRadioPlayPause()
                    }
                    .buttonStyle(.borderedProminent)
                    Button("Stop") {
                        app.stopRadio()
                    }
                    .buttonStyle(.bordered)
                }
                .padding(24)
                .background(GlzTheme.surface)
                .cornerRadius(18)
                .padding(.horizontal, 54)
                .padding(.top, 20)
            }

            if app.radioStations.isEmpty {
                Spacer()
                Text("No radio stations configured in GLZ Hub.")
                    .font(.system(size: 24))
                    .foregroundColor(GlzTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVGrid(columns: columns, spacing: 24) {
                        ForEach(app.radioStations) { st in
                            let active = app.activeRadioStation?.id == st.id && app.isRadioPlaying
                            Button {
                                app.playRadio(st)
                            } label: {
                                HStack(spacing: 16) {
                                    RemoteImageView(urlString: st.logoUrl, contentMode: .fit)
                                        .frame(width: 64, height: 64)
                                        .cornerRadius(10)
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(st.name)
                                            .font(.system(size: 21, weight: .bold))
                                            .foregroundColor(.white)
                                            .lineLimit(1)
                                        Text(st.genre)
                                            .font(.system(size: 16))
                                            .foregroundColor(active ? GlzTheme.accent : GlzTheme.textSecondary)
                                    }
                                    Spacer()
                                }
                                .padding(20)
                                .background(GlzTheme.surface)
                                .cornerRadius(16)
                                .overlay(RoundedRectangle(cornerRadius: 16).stroke(active ? GlzTheme.accent : Color.white.opacity(0.1), lineWidth: active ? 2 : 1))
                            }
                            .buttonStyle(.card)
                        }
                    }
                    .padding(.horizontal, 54)
                    .padding(.vertical, 24)
                }
            }
        }
    }
}

// MARK: - Local Weather View

struct WeatherView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        VStack(alignment: .leading, spacing: 32) {
            if let w = app.weather {
                HStack(spacing: 40) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(w.location.uppercased())
                            .font(.system(size: 22, weight: .heavy))
                            .tracking(1.6)
                            .foregroundColor(GlzTheme.accent)
                        Text("\(w.tempF)°")
                            .font(.system(size: 96, weight: .black))
                            .foregroundColor(.white)
                        Text(weatherConditionText(w.code))
                            .font(.system(size: 26, weight: .medium))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                    Spacer()
                    HStack(spacing: 36) {
                        metricCard("Feels Like", "\(w.feelsLikeF)°")
                        metricCard("Humidity", "\(w.humidity)%")
                        metricCard("Wind", "\(w.windMph) mph")
                    }
                }
                .padding(36)
                .background(GlzTheme.surface)
                .cornerRadius(22)

                Text("5-Day Forecast")
                    .font(.system(size: 28, weight: .bold))
                    .foregroundColor(.white)

                HStack(spacing: 22) {
                    ForEach(w.forecast) { day in
                        VStack(spacing: 12) {
                            Text(day.dayLabel)
                                .font(.system(size: 20, weight: .heavy))
                                .foregroundColor(GlzTheme.accent)
                            Text(weatherConditionText(day.code))
                                .font(.system(size: 16))
                                .foregroundColor(GlzTheme.textSecondary)
                                .lineLimit(1)
                            Text("\(day.highF)° / \(day.lowF)°")
                                .font(.system(size: 24, weight: .bold))
                                .foregroundColor(.white)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(24)
                        .background(GlzTheme.surface)
                        .cornerRadius(16)
                    }
                }
            } else {
                Spacer()
                Text("Loading local weather for \(app.weatherLocation)…")
                    .font(.system(size: 24))
                    .foregroundColor(GlzTheme.textSecondary)
                    .frame(maxWidth: .infinity)
                Spacer()
            }
            Spacer()
        }
        .padding(.horizontal, 54)
        .padding(.vertical, 32)
    }

    private func metricCard(_ label: String, _ value: String) -> some View {
        VStack(spacing: 8) {
            Text(label)
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(GlzTheme.textSecondary)
            Text(value)
                .font(.system(size: 32, weight: .black))
                .foregroundColor(.white)
        }
        .padding(24)
        .background(GlzTheme.surfaceElevated.opacity(0.7))
        .cornerRadius(16)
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

// MARK: - Settings View

struct SettingsView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        ScrollView(.vertical) {
            VStack(alignment: .leading, spacing: 26) {
                Text("GLZ TV Settings")
                    .font(.system(size: 36, weight: .black))
                    .foregroundColor(.white)

                VStack(spacing: 16) {
                    settingRow("Device Name", value: app.deviceName)
                    settingRow("App Version", value: "v\(AppState.appVersion) (Apple TV)")
                    settingRow("Channels Loaded", value: "\(app.channels.count)")
                    settingRow("Movies / Series Loaded", value: "\(app.movies.count)")
                    settingRow("Cloud Favorites", value: "\(app.syncState.favorites.count)")
                    settingRow("Active Reminders", value: "\(app.syncState.reminders.count)")
                }
                .padding(26)
                .background(GlzTheme.surface)
                .cornerRadius(18)

                HStack(spacing: 20) {
                    Button(app.isSyncing ? "Syncing…" : "Sync Playlist, EPG & Cloud Now") {
                        Task { await app.syncNow() }
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(app.isSyncing)

                    Button(app.captionsEnabled ? "Captions: ON" : "Captions: OFF") {
                        app.toggleCaptions()
                    }
                    .buttonStyle(.bordered)

                    Button("Unpair / Re-Pair Apple TV") {
                        app.unpairDevice()
                    }
                    .buttonStyle(.bordered)
                    .tint(GlzTheme.liveRed)
                }
            }
            .padding(.horizontal, 54)
            .padding(.vertical, 32)
        }
    }

    private func settingRow(_ label: String, value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 22, weight: .semibold))
                .foregroundColor(GlzTheme.textSecondary)
            Spacer()
            Text(value)
                .font(.system(size: 22, weight: .bold))
                .foregroundColor(.white)
        }
    }
}
