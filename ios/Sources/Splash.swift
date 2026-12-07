import SwiftUI

/// شاشة الافتتاح: علامة Ayham Group.
struct SplashView: View {
    let onDone: () -> Void
    @State private var show = false
    @State private var sweep: CGFloat = -1.2
    @State private var line: CGFloat = 0
    @State private var done = false

    private var arabicFont: Font {
        UIFont(name: "DecoTypeNaskh", size: 20) != nil ? .custom("DecoTypeNaskh", size: 30) : .system(size: 26, weight: .heavy, design: .serif)
    }

    var body: some View {
        ZStack {
            Backdrop()
            VStack(spacing: 20) {
                Image(systemName: "play.tv.fill")
                    .font(.system(size: 64))
                    .foregroundStyle(LinearGradient(colors: [.accent, .accent2], startPoint: .top, endPoint: .bottom))
                    .shadow(color: .accent2.opacity(0.6), radius: 24)
                    .scaleEffect(show ? 1 : 0.6).opacity(show ? 1 : 0)

                Text("By Ayham Group")
                    .font(.system(size: 36, weight: .light, design: .serif)).italic().tracking(2.5)
                    .foregroundStyle(LinearGradient(colors: [Color.white.opacity(0.55), .white, Color(hex: 0xF0ABFC), Color.white.opacity(0.55)],
                                                    startPoint: UnitPoint(x: sweep, y: 0.5), endPoint: UnitPoint(x: sweep + 1.2, y: 0.5)))
                    .opacity(show ? 1 : 0).offset(y: show ? 0 : 12)

                Capsule().fill(LinearGradient(colors: [.clear, .accent2, .clear], startPoint: .leading, endPoint: .trailing))
                    .frame(width: 190 * line, height: 2)

                HStack(spacing: 8) {
                    Text("صُنع بكُل حُب في الأنبار")
                        .font(arabicFont)
                        .foregroundStyle(LinearGradient(colors: [Color(hex: 0xFDE68A), Color(hex: 0xF5C518), Color(hex: 0xD97706)], startPoint: .top, endPoint: .bottom))
                    Image(systemName: "heart.fill").font(.system(size: 16)).foregroundColor(Color(hex: 0xFB7185))
                }
                .opacity(show ? 1 : 0).offset(y: show ? 0 : 16)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture { finish() }
        .task {
            withAnimation(.easeOut(duration: 0.9)) { show = true }
            withAnimation(.easeInOut(duration: 1.6).delay(0.3)) { sweep = 1 }
            withAnimation(.easeOut(duration: 1.1).delay(0.5)) { line = 1 }
            try? await Task.sleep(nanoseconds: 2_900_000_000)
            finish()
        }
    }

    private func finish() { if !done { done = true; onDone() } }
}
