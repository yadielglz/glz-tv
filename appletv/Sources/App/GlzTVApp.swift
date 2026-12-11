import SwiftUI
import GlzTVCore

@main
struct GlzTVApp: App {
    @StateObject private var appState = AppState()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(appState)
                .preferredColorScheme(.dark)
        }
    }
}

enum GlzTheme {
    static let bg = Color(hex: "#070B14")
    static let surface = Color(hex: "#0F172A")
    static let surfaceElevated = Color(hex: "#1E293B")
    static let accent = Color(hex: "#38BDF8")
    static let liveRed = Color(hex: "#EF4444")
    static let gold = Color(hex: "#F59E0B")
    static let emerald = Color(hex: "#10B981")
    static let textPrimary = Color.white
    static let textSecondary = Color(white: 0.72)

    static func color(for bucket: EpgCategoryBucket) -> Color {
        Color(hex: bucket.accentHex)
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

struct EpgPillView: View {
    let text: String
    let tint: Color

    var body: some View {
        Text(text)
            .font(.system(size: 16, weight: .heavy))
            .tracking(0.8)
            .foregroundColor(tint)
            .padding(.horizontal, 10)
            .padding(.vertical, 3)
            .background(tint.opacity(0.20))
            .overlay(
                RoundedRectangle(cornerRadius: 6)
                    .stroke(tint.opacity(0.55), lineWidth: 1)
            )
            .cornerRadius(6)
    }
}

struct RemoteImageView: View {
    let urlString: String?
    var contentMode: ContentMode = .fill

    var body: some View {
        if let urlString, let url = URL(string: urlString), !urlString.isEmpty {
            AsyncImage(url: url) { phase in
                switch phase {
                case .success(let image):
                    image
                        .resizable()
                        .aspectRatio(contentMode: contentMode)
                default:
                    GlzTheme.surfaceElevated
                }
            }
        } else {
            GlzTheme.surfaceElevated
        }
    }
}
