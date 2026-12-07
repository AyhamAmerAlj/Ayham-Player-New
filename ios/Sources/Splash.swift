import SwiftUI

private func seg(_ t: CGFloat, _ a: CGFloat, _ b: CGFloat) -> CGFloat { min(max((t - a) / (b - a), 0), 1) }
private func ease(_ x: CGFloat) -> CGFloat { let d: CGFloat = 1 - x; return 1 - d * d * d }

/// الافتتاحية السينمائية: حلقة تُرسم ويظهر فيها زر التشغيل ثم يتحول لنقطة مضيئة ينفجر منها الشعار ويظهر الاسم.
struct SplashAnim: View, Animatable {
    var p: CGFloat
    var animatableData: CGFloat { get { p } set { p = newValue } }

    private let box: CGFloat = 200
    private var r: CGFloat { box * 0.40 }
    private var draw: CGFloat { ease(seg(p, 0.05, 0.26)) }
    private var morph: CGFloat { ease(seg(p, 0.42, 0.60)) }
    private var tri: CGFloat { seg(p, 0.14, 0.26) * (1 - seg(p, 0.32, 0.40)) }
    private var dot: CGFloat { seg(p, 0.32, 0.42) * (1 - seg(p, 0.46, 0.58)) }
    private var x: CGFloat { seg(p, 0.46, 0.70) }
    private var back: CGFloat {
        let d: CGFloat = x - 1
        return 1 + 2.2 * d * d * d + 1.2 * d * d
    }
    private var tx: CGFloat { seg(p, 0.58, 0.80) }

    private var ring: some View {
        Circle().trim(from: 0, to: draw)
            .stroke(AngularGradient(colors: [Color.accent, Color.accent2, Color.accent], center: .center), style: StrokeStyle(lineWidth: 4, lineCap: .round))
            .rotationEffect(.degrees(-90))
            .frame(width: r * 2, height: r * 2)
            .scaleEffect(1 + 0.45 * morph)
            .opacity(Double(1 - morph))
    }

    private var play: some View {
        Triangle().fill(Color.white)
            .frame(width: r * 0.5, height: r * 0.62)
            .scaleEffect(1 - 0.3 * seg(p, 0.32, 0.40))
            .opacity(Double(tri))
    }

    private var spark: some View {
        let d = Double(dot)
        let colors: [Color] = [Color.white.opacity(d), Color.accent2.opacity(0.7 * d), Color.clear]
        return Circle().fill(RadialGradient(colors: colors, center: .center, startRadius: 0, endRadius: r * 0.35))
            .frame(width: r * 0.7, height: r * 0.7)
    }

    private var logo: some View {
        Image("Logo").resizable().scaledToFit()
            .frame(width: box * 0.78, height: box * 0.78)
            .clipShape(RoundedRectangle(cornerRadius: 36, style: .continuous))
            .scaleEffect(0.15 + 0.85 * back)
            .opacity(Double(min(x * 1.6, 1)))
    }

    private var title: some View {
        let a = Text("AYHAM ").foregroundColor(.white)
        let b = Text("PLAYER").foregroundColor(Color.accent2)
        return (a + b)
            .font(.custom("Cairo-Bold", size: 34)).tracking(4)
            .scaleEffect(0.88 + 0.12 * ease(tx))
            .opacity(Double(tx))
            .offset(y: (1 - ease(tx)) * 14)
    }

    private var glow: some View {
        let g = Double(0.34 * ease(seg(p, 0.05, 0.7)))
        return RadialGradient(colors: [Color.accent.opacity(g), Color.clear], center: .center, startRadius: 0, endRadius: 360)
    }

    private var credit: some View {
        VStack {
            Spacer()
            Text("صُنع بكُل حُب في الأنبار")
                .font(.custom("Cairo-Regular", size: 13)).foregroundColor(.white.opacity(0.8))
                .opacity(Double(seg(p, 0.78, 0.95))).padding(.bottom, 46)
        }
    }

    var body: some View {
        ZStack {
            Color(hex: 0x030106)
            glow
            VStack(spacing: 18) {
                ZStack { ring; play; spark; logo }.frame(width: box, height: box)
                title
            }
            credit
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
