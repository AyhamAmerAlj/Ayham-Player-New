import SwiftUI

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(.sRGB, red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255, opacity: alpha)
    }
    static var bg: Color { Themes.current.bg }
    static var bg2: Color { Themes.current.bg2 }
    static var surface: Color { Themes.current.surface }
    static var accent: Color { Themes.current.accent }
    static var accent2: Color { Themes.current.accent2 }
    static let dim = Color(hex: 0xA99BC4)
    static let gold = Color(hex: 0xF5C518)
}

struct AppTheme: Identifiable {
    let id: String, name: String
    let bg: Color, bg2: Color, surface: Color, accent: Color, accent2: Color, top: Color
    init(_ id: String, _ name: String, _ bg: UInt32, _ bg2: UInt32, _ surface: UInt32, _ accent: UInt32, _ accent2: UInt32, _ top: UInt32) {
        self.id = id; self.name = name
        self.bg = Color(hex: bg); self.bg2 = Color(hex: bg2); self.surface = Color(hex: surface)
        self.accent = Color(hex: accent); self.accent2 = Color(hex: accent2); self.top = Color(hex: top)
    }
}

enum Themes {
    static let all: [AppTheme] = [
        AppTheme("original", "الأصلي", 0x0B0614, 0x140A26, 0x1C1033, 0x7C3AED, 0xD946EF, 0x1A0B3A),
        AppTheme("blood", "أحمر دموي", 0x0B0305, 0x1A070C, 0x2A0A10, 0xB30B1C, 0xFF1E3C, 0x2A0710),
        AppTheme("royal", "ملكي", 0x0A1220, 0x0F1A2D, 0x16233A, 0x2F5DA8, 0xD4AF37, 0x12244A),
        AppTheme("ayham", "أيهم", 0x140A1F, 0x1E0F2E, 0x2A1538, 0xE0508A, 0xFF9F5A, 0x2E1038),
        AppTheme("cy19", "CY19", 0x0F0826, 0x170C38, 0x241454, 0xE0389F, 0xFFA14A, 0x241060),
        AppTheme("vic11", "VIC11", 0x150A2B, 0x1E0F3C, 0x2B1650, 0xD14B86, 0xFF8A7A, 0x2A1252),
        AppTheme("snow", "ثلجي ❄", 0x06101F, 0x0C1A33, 0x132A4D, 0x3FA9F5, 0xE53945, 0x0F2A52),
        AppTheme("dark", "داكن", 0x050505, 0x0F0F13, 0x18181E, 0x64748B, 0xCBD5E1, 0x14141A),
    ]
    static var current: AppTheme = all[0]
    static func apply(_ id: String) { current = all.first { $0.id == id } ?? all[0] }
}

struct Backdrop: View {
    var body: some View {
        ZStack {
            LinearGradient(colors: [Themes.current.top, .bg, Color.black.opacity(0.9)], startPoint: .topLeading, endPoint: .bottomTrailing)
            RadialGradient(colors: [Color.accent.opacity(0.34), .clear], center: UnitPoint(x: 0.05, y: 0.08), startRadius: 0, endRadius: 420)
            RadialGradient(colors: [Color.accent2.opacity(0.2), .clear], center: UnitPoint(x: 0.98, y: 0.88), startRadius: 0, endRadius: 380)
        }.ignoresSafeArea()
    }
}

// MARK: - Liquid Glass (iOS 26+) مع بديل زجاجي لما قبله
extension View {
    @ViewBuilder func glass(radius: CGFloat = 18, interactive: Bool = false) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            if interactive { self.glassEffect(.regular.interactive(), in: shape) } else { self.glassEffect(.regular, in: shape) }
        } else { self.background(.ultraThinMaterial, in: shape).overlay(shape.stroke(Color.white.opacity(0.14), lineWidth: 1)) }
        #else
        self.background(.ultraThinMaterial, in: shape).overlay(shape.stroke(Color.white.opacity(0.14), lineWidth: 1))
        #endif
    }

    @ViewBuilder func glassCapsule(interactive: Bool = true) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            if interactive { self.glassEffect(.regular.interactive(), in: Capsule()) } else { self.glassEffect(.regular, in: Capsule()) }
        } else { self.background(.ultraThinMaterial, in: Capsule()).overlay(Capsule().stroke(Color.white.opacity(0.16), lineWidth: 1)) }
        #else
        self.background(.ultraThinMaterial, in: Capsule()).overlay(Capsule().stroke(Color.white.opacity(0.16), lineWidth: 1))
        #endif
    }

    @ViewBuilder func glassCircle(interactive: Bool = true) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            if interactive { self.glassEffect(.regular.interactive(), in: Circle()) } else { self.glassEffect(.regular, in: Circle()) }
        } else { self.background(.ultraThinMaterial, in: Circle()).overlay(Circle().stroke(Color.white.opacity(0.16), lineWidth: 1)) }
        #else
        self.background(.ultraThinMaterial, in: Circle()).overlay(Circle().stroke(Color.white.opacity(0.16), lineWidth: 1))
        #endif
    }
}

extension View {
    /// بطاقة خفيفة (بدون زجاج حي) للعناصر المتكررة: أسرع بكثير على الشاشات عالية التحديث.
    func cardFill(radius: CGFloat = 16) -> some View {
        let s = RoundedRectangle(cornerRadius: radius, style: .continuous)
        return self.background(Color.white.opacity(0.07), in: s).overlay(s.stroke(Color.white.opacity(0.1), lineWidth: 1))
    }
    func pillFill() -> some View {
        self.background(Color.white.opacity(0.1), in: Capsule()).overlay(Capsule().stroke(Color.white.opacity(0.14), lineWidth: 1))
    }
}

struct PressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.spring(response: 0.28, dampingFraction: 0.7), value: configuration.isPressed)
            .onChange(of: configuration.isPressed) { if $0 { Sound.shared.click() } }
    }
}

/// تحميل صور مع تصغير فعلي وذاكرة مؤقتة: يمنع التقطيع أثناء التمرير على شاشات 120 هرتز.
final class ImageCache {
    static let shared = ImageCache()
    private let cache: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>(); c.totalCostLimit = 160 * 1024 * 1024; return c
    }()
    private var inflight: [String: Task<UIImage?, Never>] = [:]
    private let lock = NSLock()

    private func key(_ u: String, _ px: CGFloat) -> NSString { "\(u)|\(Int(px))" as NSString }
    func cached(_ u: String, _ px: CGFloat) -> UIImage? { cache.object(forKey: key(u, px)) }

    func load(_ u: String, _ px: CGFloat) async -> UIImage? {
        if let c = cached(u, px) { return c }
        let k = key(u, px) as String
        lock.lock()
        if let t = inflight[k] { lock.unlock(); return await t.value }
        let task = Task.detached(priority: .userInitiated) { () -> UIImage? in
            guard let url = URL(string: u), let (data, _) = try? await URLSession.shared.data(from: url) else { return nil }
            let opts: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceShouldCacheImmediately: true,
                                         kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: px]
            guard let src = CGImageSourceCreateWithData(data as CFData, nil), let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary) else { return nil }
            return UIImage(cgImage: cg)
        }
        inflight[k] = task
        lock.unlock()
        let img = await task.value
        lock.lock(); inflight[k] = nil; lock.unlock()
        if let i = img { cache.setObject(i, forKey: key(u, px), cost: Int(i.size.width * i.size.height * 4 * i.scale * i.scale)) }
        return img
    }
}

struct RemoteImage: View {
    let url: String
    var maxPixel: CGFloat = 420
    var fit = false
    @State private var img: UIImage?

    init(url: String, maxPixel: CGFloat = 420, fit: Bool = false) {
        self.url = url; self.maxPixel = maxPixel; self.fit = fit
        _img = State(initialValue: ImageCache.shared.cached(url, maxPixel))
    }

    var body: some View {
        ZStack {
            if let i = img {
                Image(uiImage: i).resizable().aspectRatio(contentMode: fit ? .fit : .fill)
            } else {
                Color.surface
                if !fit { Image(systemName: "film").foregroundColor(.dim.opacity(0.4)) }
            }
        }
        .task(id: url) {
            guard img == nil, !url.isEmpty else { return }
            let r = await ImageCache.shared.load(url, maxPixel)
            if r != nil { withAnimation(.easeOut(duration: 0.2)) { img = r } }
        }
    }
}

struct PosterCard: View {
    @EnvironmentObject var store: Store
    let item: Item
    var width: CGFloat = 112

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .topLeading) {
                RemoteImage(url: item.image)
                    .frame(width: width, height: width * 1.5)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color.white.opacity(0.08), lineWidth: 1))
                if item.rating > 0 {
                    Text("★ " + String(format: "%.1f", item.rating))
                        .font(.system(size: 11, weight: .bold)).foregroundColor(.gold)
                        .padding(.horizontal, 6).padding(.vertical, 2)
                        .background(Color.black.opacity(0.65)).clipShape(Capsule()).padding(6)
                }
            }
            .overlay(alignment: .bottom) {
                let f = store.fraction(item.key)
                if f > 0.01 {
                    GeometryReader { g in
                        ZStack(alignment: .leading) {
                            Rectangle().fill(Color.black.opacity(0.5))
                            Rectangle().fill(Color.accent2).frame(width: g.size.width * f)
                        }
                    }.frame(height: 4).clipShape(RoundedRectangle(cornerRadius: 2)).padding(.horizontal, 6).padding(.bottom, 6)
                }
            }
            Text(item.name).font(.system(size: 12, weight: .semibold)).foregroundColor(.white).lineLimit(2)
                .frame(width: width, alignment: .leading)
            if let p = store.progress[item.key], p.fraction > 0.02, p.fraction < 0.95, p.dur > 0 {
                Text("متبقي " + Fmt.hm(p.dur - p.pos)).font(.system(size: 10, weight: .medium)).foregroundColor(.accent2).frame(width: width, alignment: .leading)
            }
        }
    }
}

struct SectionTitle: View {
    let text: String
    var body: some View {
        HStack(spacing: 8) {
            RoundedRectangle(cornerRadius: 2).fill(LinearGradient(colors: [.accent, .accent2], startPoint: .top, endPoint: .bottom)).frame(width: 4, height: 18)
            Text(text).font(.system(size: 19, weight: .heavy)).foregroundColor(.white)
            Spacer()
        }.padding(.horizontal, 16)
    }
}

struct Pill: View {
    let text: String
    var body: some View {
        Text(text).font(.system(size: 12, weight: .semibold)).foregroundColor(Color(hex: 0xE5DEF5))
            .padding(.horizontal, 10).padding(.vertical, 4)
            .pillFill()
    }
}

struct Chip: View {
    let text: String
    let selected: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(text).font(.system(size: 14, weight: selected ? .bold : .medium)).foregroundColor(.white)
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background { if selected { Capsule().fill(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing)) } }
                .background { if !selected { Capsule().fill(Color.white.opacity(0.1)) } }
                .overlay(Capsule().stroke(Color.white.opacity(selected ? 0 : 0.14), lineWidth: 1))
        }.buttonStyle(PressStyle())
    }
}

struct PosterRow: View {
    let title: String
    let items: [Item]
    var body: some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: title)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 12) {
                        ForEach(items, id: \.key) { it in
                            NavigationLink(value: it) { PosterCard(item: it, width: 120) }.buttonStyle(PressStyle())
                        }
                    }.padding(.horizontal, 16)
                }
            }
        }
    }
}

struct TopRow: View {
    let title: String
    let items: [Item]
    var body: some View {
        if items.count >= 3 {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: title)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .bottom, spacing: 0) {
                        ForEach(Array(items.prefix(10).enumerated()), id: \.element.key) { i, it in
                            NavigationLink(value: it) {
                                HStack(alignment: .bottom, spacing: -22) {
                                    Text("\(i + 1)")
                                        .font(.system(size: 120, weight: .black, design: .rounded)).italic()
                                        .foregroundStyle(LinearGradient(colors: [Color.white.opacity(0.9), Color.white.opacity(0.15)], startPoint: .top, endPoint: .bottom))
                                        .frame(width: i == 9 ? 150 : 84, alignment: .trailing)
                                    RemoteImage(url: it.image).frame(width: 104, height: 156)
                                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color.white.opacity(0.1), lineWidth: 1))
                                }
                            }.buttonStyle(PressStyle())
                        }
                    }.padding(.horizontal, 12).environment(\.layoutDirection, .leftToRight)
                }
            }
        }
    }
}
