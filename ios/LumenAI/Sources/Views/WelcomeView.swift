import SwiftUI

struct WelcomeView: View {
    let onContinue: () -> Void

    @State private var logoScale: CGFloat = 0.28
    @State private var logoOpacity: Double = 0.0
    @State private var textOpacity: Double = 0.0
    @State private var buttonOffset: CGFloat = 20

    var body: some View {
        ZStack {
            Color.white.ignoresSafeArea()

            VStack(spacing: 0) {
                Spacer()

                Image("WelcomeEmblem")
                    .resizable()
                    .scaledToFill()
                    .frame(width: 118, height: 118)
                    .clipShape(Circle())
                    .overlay(
                        Circle()
                            .stroke(Color(white: 0.90), lineWidth: 1)
                    )
                    .shadow(color: .black.opacity(0.08), radius: 14, y: 6)
                    .scaleEffect(logoScale)
                    .opacity(logoOpacity)

                Spacer().frame(height: 28)

                VStack(spacing: 8) {
                    Text(LumenConstants.welcomeBrand)
                        .font(.system(size: 32, weight: .bold, design: .rounded))
                        .foregroundStyle(Color(red: 0.05, green: 0.05, blue: 0.05))

                    Text(LumenConstants.welcomeSubtitle)
                        .font(.system(size: 16, weight: .regular))
                        .foregroundStyle(Color(red: 0.43, green: 0.44, blue: 0.48))
                }
                .opacity(textOpacity)

                Spacer()

                Button(action: onContinue) {
                    Text("Continuar")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 54)
                        .background(Color(red: 0.06, green: 0.64, blue: 0.50))
                        .clipShape(Capsule())
                }
                .padding(.horizontal, 28)
                .padding(.bottom, 34)
                .opacity(textOpacity)
                .offset(y: buttonOffset)
            }
        }
        .onAppear {
            withAnimation(.spring(response: 0.72, dampingFraction: 0.72)) {
                logoScale = 1.0
                logoOpacity = 1.0
            }
            withAnimation(.easeOut(duration: 0.5).delay(0.24)) {
                textOpacity = 1.0
                buttonOffset = 0
            }
        }
    }
}
