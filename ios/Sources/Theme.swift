import SwiftUI

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(.sRGB, red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255, opacity: alpha)
    }
    static let bg = Color(hex: 0x0B0614)
    static let bg2 = Color(hex: 0x140A26)
    static let surface = Color(hex: 0x1C1033)
    static let accent = Color(hex: 0x7C3AED)
    static let accent2 = Color(hex: 0xD946EF)
    static let dim = Color(hex: 0xA99BC4)
    static let gold = Color(hex: 0xF5C518)
}

struct Backdrop: View {
    var body: some View {
        LinearGradient(colors: [Color(hex: 0x1A0B3A), .bg, Color(hex: 0x05020B)], startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea()
    }
}

struct RemoteImage: View {
    let url: String
    var body: some View {
        AsyncImage(url: URL(string: url)) { phase in
            switch phase {
            case .success(let img): img.resizable().scaledToFill()
            default: ZStack { Color.surface; Image(systemName: "film").foregroundColor(.dim.opacity(0.5)) }
            }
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
            .padding(.horizontal, 10).padding(.vertical, 3)
            .overlay(Capsule().stroke(Color.white.opacity(0.25), lineWidth: 1)).background(Capsule().fill(Color.black.opacity(0.25)))
    }
}

struct Chip: View {
    let text: String
    let selected: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(text).font(.system(size: 14, weight: selected ? .bold : .medium)).foregroundColor(.white)
                .padding(.horizontal, 14).padding(.vertical, 7)
                .background(Capsule().fill(selected ? AnyShapeStyle(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing)) : AnyShapeStyle(Color.white.opacity(0.1))))
        }.buttonStyle(.plain)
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
                            NavigationLink(value: it) { PosterCard(item: it) }.buttonStyle(.plain)
                        }
                    }.padding(.horizontal, 16)
                }
            }
        }
    }
}
