import SwiftUI
import GlzTVCore

// MARK: - Apple tvOS Broadcast Theme Palette

enum GlzTheme {
    static let bg = Color(red: 0.035, green: 0.043, blue: 0.063)       // Deep Apple TV midnight
    static let bgElevated = Color(red: 0.075, green: 0.094, blue: 0.135)
    static let surface = Color(red: 0.09, green: 0.11, blue: 0.16)
    static let surfaceElevated = Color(red: 0.13, green: 0.16, blue: 0.23)
    static let accent = Color(hex: "#38BDF8")
    static let accentStrong = Color(hex: "#0EA5E9")
    static let liveRed = Color(hex: "#FF3B30")                        // Apple system red
    static let gold = Color(hex: "#FFD60A")                           // Apple system yellow
    static let emerald = Color(hex: "#30D158")                        // Apple system green
    static let textPrimary = Color.white
    static let textSecondary = Color.white.opacity(0.68)
    static let textTertiary = Color.white.opacity(0.46)

    static let horizontalMargin: CGFloat = 80

    static func color(for bucket: EpgCategoryBucket) -> Color {
        switch bucket {
        case .sports: return Color(hex: "#30D158")
        case .movies: return Color(hex: "#FFB340")
        case .news: return Color(hex: "#FF453A")
        case .kids: return Color(hex: "#BF5AF2")
        case .entertainment: return Color(hex: "#64D2FF")
        case .general: return Color(hex: "#98A2B3")
        }
    }
}

extension Color {
    init(hex: String) {
        let cleaned = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&int)
        let r, g, b: Double
        if cleaned.count == 6 {
            r = Double((int >> 16) & 0xFF) / 255.0
            g = Double((int >> 8) & 0xFF) / 255.0
            b = Double(int & 0xFF) / 255.0
        } else {
            r = 0.22; g = 0.74; b = 0.97
        }
        self.init(red: r, green: g, blue: b)
    }
}

extension View {
    @ViewBuilder
    func safeScrollClipDisabled() -> some View {
        if #available(tvOS 17.0, *) {
            self.scrollClipDisabled()
        } else {
            self
        }
    }
}

// MARK: - Apple tvOS Glass Pill Button Style

struct GlzGlassButtonStyle: ButtonStyle {
    var prominent: Bool = false
    var tint: Color = GlzTheme.accent
    var compact: Bool = false

    func makeBody(configuration: Configuration) -> some View {
        GlzGlassButtonBody(
            configuration: configuration,
            prominent: prominent,
            tint: tint,
            compact: compact
        )
    }
}

private struct GlzGlassButtonBody: View {
    @Environment(\.isFocused) private var isFocused
    let configuration: ButtonStyle.Configuration
    let prominent: Bool
    let tint: Color
    let compact: Bool

    var body: some View {
        let bgFill: Color = {
            if isFocused {
                return prominent ? .white : .white.opacity(0.94)
            }
            if prominent {
                return tint.opacity(0.88)
            }
            return Color.white.opacity(0.14)
        }()

        let fgColor: Color = {
            if isFocused {
                return .black
            }
            return .white
        }()

        configuration.label
            .font(.system(size: compact ? 19 : 22, weight: .semibold, design: .rounded))
            .foregroundColor(fgColor)
            .padding(.horizontal, compact ? 22 : 30)
            .padding(.vertical, compact ? 11 : 15)
            .background {
                ZStack {
                    if !isFocused && !prominent {
                        Capsule().fill(.ultraThinMaterial)
                    }
                    Capsule().fill(bgFill)
                }
            }
            .overlay(
                Capsule()
                    .stroke(
                        isFocused ? Color.white : Color.white.opacity(prominent ? 0.35 : 0.18),
                        lineWidth: isFocused ? 2 : 1
                    )
            )
            .scaleEffect(configuration.isPressed ? 0.97 : (isFocused ? 1.07 : 1.0))
            .shadow(
                color: isFocused ? Color.black.opacity(0.55) : Color.black.opacity(0.22),
                radius: isFocused ? 22 : 8,
                y: isFocused ? 12 : 4
            )
            .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
            .animation(.easeOut(duration: 0.1), value: configuration.isPressed)
    }
}

// MARK: - Apple tvOS Circular Icon Glass Button Style (OSD & PiP)

struct GlzGlassIconButtonStyle: ButtonStyle {
    var size: CGFloat = 56
    var tint: Color = .white

    func makeBody(configuration: Configuration) -> some View {
        GlzGlassIconButtonBody(configuration: configuration, size: size, tint: tint)
    }
}

private struct GlzGlassIconButtonBody: View {
    @Environment(\.isFocused) private var isFocused
    let configuration: ButtonStyle.Configuration
    let size: CGFloat
    let tint: Color

    var body: some View {
        configuration.label
            .font(.system(size: size * 0.38, weight: .semibold))
            .foregroundColor(isFocused ? .black : tint)
            .frame(width: size, height: size)
            .background {
                ZStack {
                    if !isFocused {
                        Circle().fill(.ultraThinMaterial)
                        Circle().fill(Color.white.opacity(0.12))
                    } else {
                        Circle().fill(Color.white)
                    }
                }
            }
            .overlay(
                Circle().stroke(isFocused ? Color.white : Color.white.opacity(0.22), lineWidth: isFocused ? 2 : 1)
            )
            .scaleEffect(configuration.isPressed ? 0.94 : (isFocused ? 1.12 : 1.0))
            .shadow(color: .black.opacity(isFocused ? 0.55 : 0.25), radius: isFocused ? 18 : 6, y: isFocused ? 10 : 3)
            .animation(.spring(response: 0.22, dampingFraction: 0.76), value: isFocused)
    }
}

// MARK: - Apple tvOS Filter Chip Style (Category / Genre / Season)

struct GlzFilterPillStyle: ButtonStyle {
    var isSelected: Bool

    func makeBody(configuration: Configuration) -> some View {
        GlzFilterPillBody(configuration: configuration, isSelected: isSelected)
    }
}

private struct GlzFilterPillBody: View {
    @Environment(\.isFocused) private var isFocused
    let configuration: ButtonStyle.Configuration
    let isSelected: Bool

    var body: some View {
        configuration.label
            .font(.system(size: 19, weight: (isSelected || isFocused) ? .bold : .medium, design: .rounded))
            .foregroundColor(isFocused ? .black : (isSelected ? .white : GlzTheme.textSecondary))
            .padding(.horizontal, 22)
            .padding(.vertical, 10)
            .background {
                if isFocused {
                    Capsule().fill(Color.white)
                } else if isSelected {
                    Capsule().fill(GlzTheme.accent.opacity(0.28))
                } else {
                    Capsule().fill(.ultraThinMaterial)
                }
            }
            .overlay(
                Capsule().stroke(
                    isFocused ? Color.white : (isSelected ? GlzTheme.accent.opacity(0.85) : Color.white.opacity(0.15)),
                    lineWidth: isFocused ? 2 : 1.2
                )
            )
            .scaleEffect(configuration.isPressed ? 0.96 : (isFocused ? 1.06 : 1.0))
            .shadow(color: .black.opacity(isFocused ? 0.45 : 0.15), radius: isFocused ? 14 : 4, y: isFocused ? 8 : 2)
            .animation(.spring(response: 0.22, dampingFraction: 0.78), value: isFocused)
    }
}

// MARK: - Apple tvOS Focusable Cinema Card Style (Movies, Channels, Sports, Radio)

struct GlzFocusCardStyle: ButtonStyle {
    var cornerRadius: CGFloat = 18
    var scaleAmount: CGFloat = 1.06

    func makeBody(configuration: Configuration) -> some View {
        GlzFocusCardBody(configuration: configuration, cornerRadius: cornerRadius, scaleAmount: scaleAmount)
    }
}

private struct GlzFocusCardBody: View {
    @Environment(\.isFocused) private var isFocused
    let configuration: ButtonStyle.Configuration
    let cornerRadius: CGFloat
    let scaleAmount: CGFloat

    var body: some View {
        configuration.label
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(
                        isFocused ? Color.white.opacity(0.95) : Color.white.opacity(0.10),
                        lineWidth: isFocused ? 3.5 : 1
                    )
            )
            .scaleEffect(configuration.isPressed ? 0.98 : (isFocused ? scaleAmount : 1.0))
            .shadow(
                color: Color.black.opacity(isFocused ? 0.68 : 0.28),
                radius: isFocused ? 30 : 10,
                y: isFocused ? 18 : 6
            )
            .zIndex(isFocused ? 5 : 0)
            .animation(.spring(response: 0.26, dampingFraction: 0.78), value: isFocused)
            .animation(.easeOut(duration: 0.1), value: configuration.isPressed)
    }
}

// MARK: - Apple tvOS Focusable Guide / Episode Row Style

struct GlzFocusRowStyle: ButtonStyle {
    var accent: Color = GlzTheme.accent
    var isActive: Bool = false
    var translucent: Bool = false

    func makeBody(configuration: Configuration) -> some View {
        GlzFocusRowBody(configuration: configuration, accent: accent, isActive: isActive, translucent: translucent)
    }
}

private struct GlzFocusRowBody: View {
    @Environment(\.isFocused) private var isFocused
    let configuration: ButtonStyle.Configuration
    let accent: Color
    let isActive: Bool
    let translucent: Bool

    var body: some View {
        configuration.label
            .background {
                ZStack(alignment: .leading) {
                    if translucent {
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .fill(.ultraThinMaterial)
                    }
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(
                            isFocused
                                ? Color.white.opacity(translucent ? 0.22 : 0.16)
                                : (translucent ? Color.black.opacity(0.42) : GlzTheme.surface.opacity(0.92))
                        )
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(accent.opacity(isFocused ? 0.16 : (isActive ? 0.12 : 0.05)))
                    Rectangle()
                        .fill(accent)
                        .frame(width: isFocused ? 6 : 4)
                }
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(
                        isFocused ? Color.white.opacity(0.92) : (isActive ? accent.opacity(0.75) : Color.white.opacity(0.09)),
                        lineWidth: isFocused ? 2.5 : (isActive ? 1.5 : 1)
                    )
            )
            .scaleEffect(configuration.isPressed ? 0.99 : (isFocused ? 1.022 : 1.0))
            .shadow(
                color: Color.black.opacity(isFocused ? 0.55 : 0.18),
                radius: isFocused ? 24 : 8,
                y: isFocused ? 12 : 4
            )
            .zIndex(isFocused ? 4 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
    }
}

// MARK: - Reusable Apple tvOS Badges & Media Views

struct EpgPillView: View {
    let text: String
    let tint: Color

    var body: some View {
        Text(text)
            .font(.system(size: 14, weight: .heavy, design: .rounded))
            .tracking(0.6)
            .foregroundColor(tint)
            .padding(.horizontal, 9)
            .padding(.vertical, 3)
            .background(tint.opacity(0.20))
            .overlay(
                RoundedRectangle(cornerRadius: 6, style: .continuous)
                    .stroke(tint.opacity(0.55), lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
    }
}

struct GlzSectionHeader: View {
    let title: String
    var subtitle: String? = nil

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 14) {
            Text(title)
                .font(.system(size: 30, weight: .bold, design: .rounded))
                .foregroundColor(.white)
            if let subtitle, !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 18, weight: .medium, design: .rounded))
                    .foregroundColor(GlzTheme.textTertiary)
            }
            Spacer()
        }
    }
}

struct RemoteImageView: View {
    let urlString: String?
    var contentMode: ContentMode = .fill

    var body: some View {
        if let urlString, let url = URL(string: urlString), !urlString.isEmpty {
            AsyncImage(url: url, transaction: Transaction(animation: .easeInOut(duration: 0.22))) { phase in
                switch phase {
                case .success(let image):
                    image
                        .resizable()
                        .aspectRatio(contentMode: contentMode)
                default:
                    GlzTheme.bgElevated
                }
            }
        } else {
            GlzTheme.bgElevated
        }
    }
}
