import SwiftUI
import UIKit

/// يستخرج لون البوستر المهيمن ويحوّله إلى ألوان للواجهة (لون مضيء + لون غامق للخلفية).
@MainActor
final class PosterPalette: ObservableObject {
    @Published var main = Color.accent
    @Published var deep = Color(hex: 0x1A0B3A)
    @Published var light = Color(hex: 0xF0ABFC)
    private static var cache: [String: (Color, Color, Color)] = [:]

    func load(_ urlString: String) async {
        if let c = Self.cache[urlString] { main = c.0; deep = c.1; light = c.2; return }
        guard let u = URL(string: urlString), let (data, _) = try? await URLSession.shared.data(from: u),
              let cg = UIImage(data: data)?.cgImage else { return }
        let n = 24
        var px = [UInt8](repeating: 0, count: n * n * 4)
        guard let ctx = CGContext(data: &px, width: n, height: n, bitsPerComponent: 8, bytesPerRow: n * 4,
                                  space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return }
        ctx.interpolationQuality = .medium
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: n, height: n))
        var r = 0.0, g = 0.0, b = 0.0, wsum = 0.0
        for i in 0..<(n * n) {
            let pr = Double(px[i * 4]) / 255, pg = Double(px[i * 4 + 1]) / 255, pb = Double(px[i * 4 + 2]) / 255
            var h: CGFloat = 0, s: CGFloat = 0, v: CGFloat = 0, a: CGFloat = 0
            UIColor(red: pr, green: pg, blue: pb, alpha: 1).getHue(&h, saturation: &s, brightness: &v, alpha: &a)
            let w = Double(s) * Double(s) * (0.15 + Double(v))      // يفضّل الألوان الزاهية
            r += pr * w; g += pg * w; b += pb * w; wsum += w
        }
        guard wsum > 0.0001 else { return }
        let base = UIColor(red: r / wsum, green: g / wsum, blue: b / wsum, alpha: 1)
        var h: CGFloat = 0, s: CGFloat = 0, v: CGFloat = 0, a: CGFloat = 0
        base.getHue(&h, saturation: &s, brightness: &v, alpha: &a)
        let m = UIColor(hue: h, saturation: min(1, max(s, 0.5)), brightness: min(0.95, max(v, 0.6)), alpha: 1)
        let d = UIColor(hue: h, saturation: min(0.85, max(s, 0.45)), brightness: 0.2, alpha: 1)
        let l = UIColor(hue: h, saturation: max(0.2, min(1, s) * 0.5), brightness: 1, alpha: 1)
        let pair = (Color(m), Color(d), Color(l))
        Self.cache[urlString] = pair
        withAnimation(.easeInOut(duration: 0.7)) { main = pair.0; deep = pair.1; light = pair.2 }
    }
}
