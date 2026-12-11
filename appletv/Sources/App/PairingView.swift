import SwiftUI

struct PairingView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        ZStack {
            // Subtle Apple TV ambient radial spotlight background
            RadialGradient(
                colors: [GlzTheme.accent.opacity(0.18), GlzTheme.bg, Color.black],
                center: .top,
                startRadius: 80,
                endRadius: 960
            )
            .ignoresSafeArea()

            VStack(spacing: 42) {
                HStack(spacing: 20) {
                    Image("GlzLogo")
                        .resizable()
                        .scaledToFit()
                        .frame(height: 76)
                        .shadow(color: GlzTheme.accent.opacity(0.35), radius: 22)
                    VStack(alignment: .leading, spacing: 4) {
                        Text("GLZ TV")
                            .font(.system(size: 50, weight: .bold, design: .rounded))
                            .foregroundColor(.white)
                        Text("Apple TV  ·  v\(AppState.appVersion)")
                            .font(.system(size: 20, weight: .medium, design: .rounded))
                            .foregroundColor(GlzTheme.textSecondary)
                    }
                }

                VStack(spacing: 24) {
                    Text("SIGN IN WITH GLZ HUB")
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .tracking(2.4)
                        .foregroundColor(GlzTheme.accent)

                    if app.pairingCode.isEmpty {
                        ProgressView()
                            .scaleEffect(1.6)
                            .padding(.vertical, 28)
                    } else {
                        Text(app.pairingCode)
                            .font(.system(size: 76, weight: .heavy, design: .monospaced))
                            .tracking(10)
                            .foregroundColor(.white)
                            .padding(.horizontal, 56)
                            .padding(.vertical, 24)
                            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 22, style: .continuous)
                                    .stroke(GlzTheme.accent.opacity(0.55), lineWidth: 1.5)
                            )
                    }

                    Text(app.pairingStatus)
                        .font(.system(size: 22, weight: .regular, design: .rounded))
                        .foregroundColor(GlzTheme.textSecondary)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: 760)
                }
                .padding(.horizontal, 60)
                .padding(.vertical, 44)
                .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 30, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 30, style: .continuous)
                        .stroke(Color.white.opacity(0.16), lineWidth: 1)
                )
                .shadow(color: .black.opacity(0.55), radius: 36, y: 18)

                Button("Generate New Code") {
                    Task { await app.startPairingFlow() }
                }
                .buttonStyle(GlzGlassButtonStyle(prominent: true))
            }
            .padding(64)
        }
    }
}
