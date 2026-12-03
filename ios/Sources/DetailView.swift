import SwiftUI

struct DetailView: View {
    @EnvironmentObject var store: Store
    let item: Item
    @State private var details = Details()
    @State private var info = SeriesInfo()
    @State private var season = 1
    @State private var loaded = false

    private var backdrop: String { details.backdrop.isEmpty ? item.image : details.backdrop }

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    ZStack(alignment: .bottomLeading) {
                        RemoteImage(url: backdrop).frame(height: 360).clipped()
                        LinearGradient(colors: [.clear, Color.bg.opacity(0.6), Color.bg], startPoint: .top, endPoint: .bottom)
                        HStack(alignment: .bottom, spacing: 14) {
                            RemoteImage(url: item.image).frame(width: 100, height: 150).clipShape(RoundedRectangle(cornerRadius: 12))
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.white.opacity(0.2), lineWidth: 1)).shadow(radius: 10)
                            VStack(alignment: .leading, spacing: 8) {
                                Text(item.name).font(.system(size: 24, weight: .black)).foregroundColor(.white).lineLimit(3).shadow(color: .black, radius: 6, y: 2)
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 6) {
                                        let r = details.rating.isEmpty || details.rating == "0" ? (item.rating > 0 ? String(format: "%.1f", item.rating) : "") : details.rating
                                        if !r.isEmpty { Text("★ " + r).font(.system(size: 14, weight: .bold)).foregroundColor(.gold) }
                                        if !details.year.isEmpty { Pill(text: details.year) }
                                        if !details.duration.isEmpty { Pill(text: details.duration) }
                                        ForEach(genres, id: \.self) { Pill(text: $0) }
                                    }
                                }
                            }
                        }.padding(16)
                    }

                    HStack(spacing: 10) {
                        if item.kind == .movie {
                            Button { store.playMovie(item) } label: {
                                Label(store.fraction(item.key) > 0.02 ? "أكمل المشاهدة" : "شاهد الآن", systemImage: "play.fill").font(.system(size: 17, weight: .bold))
                                    .frame(maxWidth: .infinity).padding(.vertical, 13).foregroundColor(Color(hex: 0x1A0B33)).background(Color.white).clipShape(Capsule())
                            }
                        }
                        Button { store.toggleFav(item) } label: {
                            Image(systemName: store.isFav(item) ? "heart.fill" : "heart").font(.system(size: 20))
                                .frame(width: 50, height: 48).foregroundColor(store.isFav(item) ? .accent2 : .white).background(Color.white.opacity(0.15)).clipShape(Circle())
                        }
                    }.padding(.horizontal, 16)

                    if !details.plot.isEmpty {
                        Text(details.plot).font(.system(size: 15)).foregroundColor(Color(hex: 0xE5DEF5)).lineSpacing(4).padding(.horizontal, 16)
                    } else if !loaded { ProgressView().tint(.white).frame(maxWidth: .infinity) }
                    if !details.cast.isEmpty {
                        Text("طاقم العمل: " + details.cast).font(.system(size: 13)).foregroundColor(.dim).padding(.horizontal, 16)
                    }

                    if item.kind == .series { seriesSection }
                }
                .padding(.bottom, 40)
            }
            .ignoresSafeArea(edges: .top)
        }
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
    }

    private var genres: [String] {
        details.genre.split(whereSeparator: { ",/".contains($0) }).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }.prefix(3).map { $0 }
    }

    @ViewBuilder private var seriesSection: some View {
        let seasons = info.seasons.keys.sorted()
        if seasons.count > 1 {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) { ForEach(seasons, id: \.self) { s in Chip(text: "الموسم \(s)", selected: s == season) { season = s } } }.padding(.horizontal, 16)
            }
        }
        let eps = info.seasons[season] ?? []
        VStack(spacing: 10) {
            ForEach(eps) { e in
                Button { store.playEpisode(e, series: item) } label: {
                    HStack(spacing: 12) {
                        ZStack(alignment: .bottomLeading) {
                            RemoteImage(url: e.image.isEmpty ? item.image : e.image).frame(width: 140, height: 80).clipped()
                            let f = store.fraction(e.key)
                            if f > 0.01 { Rectangle().fill(Color.accent2).frame(width: 140 * f, height: 3) }
                        }.clipShape(RoundedRectangle(cornerRadius: 10))
                        VStack(alignment: .leading, spacing: 3) {
                            Text("\(e.num). " + e.title).font(.system(size: 15, weight: .bold)).foregroundColor(.white).lineLimit(2)
                            if !e.duration.isEmpty { Text(e.duration).font(.system(size: 12)).foregroundColor(.accent2) }
                            if !e.plot.isEmpty { Text(e.plot).font(.system(size: 12)).foregroundColor(.dim).lineLimit(2) }
                        }
                        Spacer(minLength: 0)
                        Image(systemName: store.fraction(e.key) > 0.92 ? "checkmark.circle.fill" : "play.circle").foregroundColor(store.fraction(e.key) > 0.92 ? .green : .white.opacity(0.8)).font(.system(size: 22))
                    }
                    .padding(8).background(RoundedRectangle(cornerRadius: 14).fill(Color.white.opacity(0.07)))
                }.buttonStyle(.plain)
            }
        }.padding(.horizontal, 16)
    }

    private func load() async {
        guard let api = store.api else { return }
        if item.kind == .series {
            if let s = try? await api.seriesInfo(item.id) {
                info = s; details = s.details
                season = s.seasons.keys.sorted().first ?? 1
            }
        } else if let d = try? await api.movieDetails(item.id) { details = d }
        loaded = true
    }
}
