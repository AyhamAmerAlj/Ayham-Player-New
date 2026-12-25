import SwiftUI
import UIKit

/// مناسبة الكرسمس: من 25/12/2026 إلى 1/1/2027 (23:59) بتوقيت بغداد، ثم تختفي كل مظاهرها تلقائيًا.
enum XmasSeason {
    private static let tz = TimeZone(identifier: "Asia/Baghdad") ?? .current
    private static func at(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 0, _ mi: Int = 0, _ s: Int = 0) -> Date {
        var c = Calendar(identifier: .gregorian); c.timeZone = tz
        return c.date(from: DateComponents(year: y, month: m, day: d, hour: h, minute: mi, second: s)) ?? .distantPast
    }
    static var active: Bool { let n = Date(); return n >= at(2026, 12, 25) && n <= at(2027, 1, 1, 23, 59, 59) }

    static func banner() -> String {
        let left = at(2027, 1, 1).timeIntervalSinceNow
        if left <= 0 { return "🎆 سنة جديدة سعيدة 2027" }
        let d = Int(left) / 86400, h = (Int(left) / 3600) % 24, m = (Int(left) / 60) % 60
        return "🎄 كل عام وأنتم بخير  ·  باقي " + (d > 0 ? "\(d) يوم و " : "") + "\(h) ساعة و \(m) دقيقة لرأس السنة"
    }

    /// يطبّق/يرجع الثيم والأيقونة تلقائيًا مرة واحدة عند بداية المناسبة ونهايتها.
    static func sync(themeID: inout String) {
        let ud = UserDefaults.standard
        let applied = ud.bool(forKey: "xmas_applied")
        if active {
            if !applied {
                ud.set(themeID, forKey: "xmas_prev_theme")
                themeID = "snow"
                ud.set(true, forKey: "xmas_applied")
            }
        } else if applied {
            if themeID == "snow" { themeID = ud.string(forKey: "xmas_prev_theme") ?? "original" }
            ud.set(false, forKey: "xmas_applied")
        }
    }

    /// الأيقونة: تُطبَّق بعد استقرار التطبيق مع إعادة المحاولة، وتُرجَع للأصلية بعد انتهاء المناسبة.
    @MainActor static func syncIcon(retries: Int = 3, completion: ((String?) -> Void)? = nil) {
        let app = UIApplication.shared
        let want: String? = (active && (UserDefaults.standard.object(forKey: "xmas_icon_pref") as? Bool ?? true)) ? "Xmas" : nil
        if app.alternateIconName == want { completion?(nil); return }
        guard app.supportsAlternateIcons else { completion?("الجهاز أو أداة التوقيع لا تدعم تغيير الأيقونة"); return }
        app.setAlternateIconName(want) { err in
            if let err = err {
                if retries > 0 {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 2) { syncIcon(retries: retries - 1, completion: completion) }
                } else { completion?(err.localizedDescription) }
            } else { completion?(nil) }
        }
    }
}

private struct Flake { let x, y, r, speed, amp, freq, ph, a: Double; let layer: Int }

/// ثلج واقعي بثلاث طبقات عمق مع رياح وتمايل (يُرسم بـ Canvas بدون إعادة بناء الواجهة).
struct SnowOverlay: View {
    private static let flakes: [Flake] = {
        var g = SystemRandomNumberGenerator()
        var seed: UInt64 = 2026
        func rnd() -> Double { seed = seed &* 6364136223846793005 &+ 1442695040888963407; return Double((seed >> 33) & 0xFFFFFF) / Double(0xFFFFFF) }
        _ = g
        return (0..<110).map { i in
            let layer = i % 5 == 0 ? 2 : (i % 5 <= 2 ? 1 : 0)
            let base: Double = layer == 2 ? 3.6 : (layer == 1 ? 2.1 : 1.2)
            let sp: Double = layer == 2 ? 0.11 : (layer == 1 ? 0.075 : 0.05)
            return Flake(x: rnd(), y: rnd(), r: base * (0.8 + rnd() * 0.5), speed: sp * (0.85 + rnd() * 0.3),
                         amp: (10 + rnd() * 22) * Double(layer + 1), freq: 0.4 + rnd() * 0.9, ph: rnd() * 6.28,
                         a: layer == 2 ? 0.55 : (layer == 1 ? 0.78 : 0.9), layer: layer)
        }
    }()

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 40.0)) { tl in
            Canvas { ctx, size in
                let t = tl.date.timeIntervalSinceReferenceDate
                let wind = sin(t * 0.23) * 36 + sin(t * 0.61) * 12
                for f in Self.flakes {
                    let yy = ((f.y + t * f.speed).truncatingRemainder(dividingBy: 1)) * (size.height + 30) - 15
                    var xx = (f.x * size.width + sin(t * f.freq + f.ph) * f.amp + wind * Double(f.layer + 1) * 0.5).truncatingRemainder(dividingBy: size.width)
                    if xx < 0 { xx += size.width }
                    if f.layer == 2 {
                        let big = f.r * 2.1
                        ctx.fill(Path(ellipseIn: CGRect(x: xx - big, y: yy - big, width: big * 2, height: big * 2)), with: .color(.white.opacity(0.10)))
                        ctx.fill(Path(ellipseIn: CGRect(x: xx - f.r, y: yy - f.r, width: f.r * 2, height: f.r * 2)), with: .color(.white.opacity(f.a * 0.55)))
                    } else {
                        ctx.fill(Path(ellipseIn: CGRect(x: xx - f.r, y: yy - f.r, width: f.r * 2, height: f.r * 2)), with: .color(.white.opacity(f.a * (f.layer == 1 ? 0.85 : 0.7))))
                    }
                }
            }
        }
        .ignoresSafeArea().allowsHitTesting(false)
    }
}

struct XmasBanner: View {
    @State private var text = XmasSeason.banner()
    private let timer = Timer.publish(every: 30, on: .main, in: .common).autoconnect()
    var body: some View {
        Text(text).font(.system(size: 13, weight: .bold)).foregroundColor(.white)
            .padding(.horizontal, 16).padding(.vertical, 7).glassCapsule(interactive: false)
            .onReceive(timer) { _ in text = XmasSeason.banner() }
    }
}
