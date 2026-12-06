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
        ZStack {
            LinearGradient(colors: [Color(hex: 0x1A0B3A), .bg, Color(hex: 0x05020B)], startPoint: .topLeading, endPoint: .bottomTrailing)
            Circle().fill(Color.accent.opacity(0.35)).frame(width: 360).blur(radius: 90).offset(x: -140, y: -260)
            Circle().fill(Color.accent2.opacity(0.22)).frame(width: 300).blur(radius: 100).offset(x: 160, y: 300)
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

struct PressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.spring(response: 0.28, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

struct RemoteImage: View {
    let url: String
    var body: some View {
        AsyncImage(url: URL(string: url), transaction: Transaction(animation: .easeOut(duration: 0.3))) { phase in
            switch phase {
            case .success(let img): img.resizable().scaledToFill().transition(.opacity)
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
            .padding(.horizontal, 10).padding(.vertical, 4)
            .glassCapsule(interactive: false)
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
                .glassCapsule()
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
                                        .shadow(color: .black.opacity(0.6), radius: 8).frame(width: i == 9 ? 150 : 84, alignment: .trailing)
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
