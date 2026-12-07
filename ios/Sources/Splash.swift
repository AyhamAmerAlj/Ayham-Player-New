import SwiftUI

private func seg(_ t: CGFloat, _ a: CGFloat, _ b: CGFloat) -> CGFloat { min(max((t - a) / (b - a), 0), 1) }
private func ease(_ x: CGFloat) -> CGFloat { 1 - pow(1 - x, 3) }

/// الافتتاحية السينمائية: حلقة تُرسم ويظهر فيها زر التشغيل ثم يتحول لنقطة مضيئة ينفجر منها الشعار ويظهر الاسم.
struct SplashAnim: View, Animatable {
    var p: CGFloat
    var animatableData: CGFloat { get { p } set { p = newValue } }

    var body: some View {
        let violet = Color.accent, magenta = Color.accent2
        let box: CGFloat = 200
        let r = box * 0.40
        let draw = ease(seg(p, 0.05, 0.26))
        let morph = ease(seg(p, 0.42, 0.60))
        let tri = seg(p, 0.14, 0.26) * (1 - seg(p, 0.32, 0.40))
        let dot = seg(p, 0.32, 0.42) * (1 - seg(p, 0.46, 0.58))
        let x = seg(p, 0.46, 0.70)
        let back = 1 + 2.2 * pow(x - 1, 3) + 1.2 * pow(x - 1, 2)
        let tx = seg(p, 0.58, 0.80)

        ZStack {
            Color(hex: 0x030106)
            RadialGradient(colors: [violet.opacity(0.34 * ease(seg(p, 0.05, 0.7))), .clear], center: .center, startRadius: 0, endRadius: 360)
            VStack(spacing: 18) {
                ZStack {
                    Circle().trim(from: 0, to: draw)
                        .stroke(AngularGradient(colors: [violet, magenta, violet], center: .center), style: StrokeStyle(lineWidth: 4, lineCap: .round))
                        .rotationEffect(.degrees(-90)).frame(width: r * 2, height: r * 2)
                        .scaleEffect(1 + 0.45 * morph).opacity(Double(1 - morph))
                    Triangle().fill(Color.white).frame(width: r * 0.5, height: r * 0.62)
                        .scaleEffect(1 - 0.3 * seg(p, 0.32, 0.40)).opacity(Double(tri))
                    Circle().fill(RadialGradient(colors: [.white.opacity(Double(dot)), magenta.opacity(0.7 * Double(dot)), .clear], center: .center, startRadius: 0, endRadius: r * 0.35))
                        .frame(width: r * 0.7, height: r * 0.7)
                    Image("Logo").resizable().scaledToFit().frame(width: box * 0.78, height: box * 0.78)
                        .clipShape(RoundedRectangle(cornerRadius: 36, style: .continuous))
                        .scaleEffect(0.15 + 0.85 * back).opacity(Double(min(x * 1.6, 1)))
                }.frame(width: box, height: box)

                (Text("AYHAM ").foregroundColor(.white) + Text("PLAYER").foregroundColor(magenta))
                    .font(.custom("Cairo-Bold", size: 34)).tracking(4)
                    .scaleEffect(0.88 + 0.12 * ease(tx)).opacity(Double(tx)).offset(y: (1 - ease(tx)) * 14)
            }
            // علامة صغيرة أسفل الشاشة
            VStack {
                Spacer()
                Text("صُنع بكُل حُب في الأنبار")
                    .font(.custom("Cairo-Regular", size: 13)).foregroundColor(.white.opacity(0.8))
                    .opacity(Double(seg(p, 0.78, 0.95))).padding(.bottom, 46)
            }
        }.ignoresSafeArea()
    }
}

struct Triangle: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: r.minX, y: r.minY)); p.addLine(to: CGPoint(x: r.minX, y: r.maxY)); p.addLine(to: CGPoint(x: r.maxX, y: r.midY)); p.closeSubpath()
        return p
    }
}

struct SplashView: View {
    let onDone: () -> Void
    @State private var p: CGFloat = 0
    @State private var done = false

    var body: some View {
        SplashAnim(p: p)
            .contentShape(Rectangle())
            .onTapGesture { finish() }
            .task {
                var w = 0
                while !Sound.shared.isReady && w < 20 { try? await Task.sleep(nanoseconds: 50_000_000); w += 1 }
                Sound.shared.splash()
                withAnimation(.linear(duration: 2.6)) { p = 1 }
                try? await Task.sleep(nanoseconds: 3_100_000_000)
                finish()
            }
    }

    private func finish() { if !done { done = true; onDone() } }
}
