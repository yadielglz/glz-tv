import SwiftUI

struct PairingView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        VStack(spacing: 34) {
            HStack(spacing: 18) {
                Image("GlzLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(height: 68)
                VStack(alignment: .leading, spacing: 4) {
                    Text("GLZ TV")
                        .font(.system(size: 46, weight: .black))
                        .foregroundColor(.white)
                    Text("Apple TV · v\(AppState.appVersion)")
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundColor(GlzTheme.accent)
                }
            }

            VStack(spacing: 18) {
                Text("PAIR THIS APPLE TV IN GLZ HUB")
                    .font(.system(size: 18, weight: .heavy))
                    .tracking(2.0)
                    .foregroundColor(GlzTheme.textSecondary)

                if app.pairingCode.isEmpty {
                    ProgressView()
                        .scaleEffect(1.6)
                        .padding(.vertical, 24)
                } else {
                    Text(app.pairingCode)
                        .font(.system(size: 74, weight: .black, design: .monospaced))
                        .tracking(8)
                        .foregroundColor(GlzTheme.accent)
                        .padding(.horizontal, 48)
                        .padding(.vertical, 22)
                        .background(GlzTheme.surface)
                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(GlzTheme.accent.opacity(0.6), lineWidth: 2.5))
                        .cornerRadius(20)
                }

                Text(app.pairingStatus)
                    .font(.system(size: 22))
                    .foregroundColor(GlzTheme.textSecondary)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: 820)
            }
            .padding(44)
            .background(GlzTheme.surface.opacity(0.75))
            .cornerRadius(26)

            Button("Generate New Code") {
                Task { await app.startPairingFlow() }
            }
            .buttonStyle(.borderedProminent)
        }
        .padding(60)
    }
}
