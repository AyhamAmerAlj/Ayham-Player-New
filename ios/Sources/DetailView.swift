import SwiftUI

struct DetailView: View {
    @EnvironmentObject var store: Store
    let item: Item
    @StateObject private var palette = PosterPalette()
    @State private var details = Details()
    @State private var info = SeriesInfo()
    @State private var season = 1
    @State private var loaded = false
    @State private var plotOpen = false
    @Environment(\.openURL) private var openURL

    private var backdrop: String { details.backdrop.isEmpty ? item.image : details.backdrop }
    private var ratingText: String {
        if let r = Double(details.rating), r > 0 { return String(format: "%.1f", r) }
        return item.rating > 0 ? String(format: "%.1f", item.rating) : ""
    }
    private var genres: [String] {
        details.genre.split(whereSeparator: { ",/".contains($0) }).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }.prefix(4).map { $0 }
    }
    private var allEpisodes: [Episode] { info.seasons.keys.sorted().flatMap { info.seasons[$0] ?? [] }.sorted { ($0.season, $0.num) < ($1.season, $1.num) } }

    /// الحلقة التالية للمشاهدة: آخر حلقة بدأتها إن لم تنتهِ، وإلا التي بعدها، وإلا الأولى.
    private var nextEpisode: Episode? {
        let eps = allEpisodes
        guard !eps.isEmpty else { return nil }
        let last = eps.compactMap { e in store.progress[e.key].map { (e, $0.updated) } }.max { $0.1 < $1.1 }?.0
        if let l = last, let i = eps.firstIndex(of: l) {
            if store.fraction(l.key) < 0.92 { return l }
            return i + 1 < eps.count ? eps[i + 1] : l
        }
        return eps.first
    }

    var body: some View {
        ZStack {
            LinearGradient(colors: [palette.deep, Color.bg], startPoint: .top, endPoint: .init(x: 0.5, y: 0.75)).ignoresSafeArea()
            RadialGradient(colors: [palette.main.opacity(0.3), .clear], center: UnitPoint(x: 0.95, y: 0.2), startRadius: 0, endRadius: 420).ignoresSafeArea()

            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    hero
                    VStack(alignment: .leading, spacing: 18) {
                        titleBlock
                        actions
                        plotBlock
                        if item.kind == .series { seriesBlock }
                        if !details.cast.isEmpty { castBlock }
                    }.padding(.horizontal, 18).padding(.top, -34)
                    similar.padding(.top, 26)
                }.padding(.bottom, 50)
            }
            .ignoresSafeArea(edges: .top)
        }
        .toolbarBackground(.hidden, for: .navigationBar)
        .navigationBarTitleDisplayMode(.inline)
        .task { await palette.load(item.image) }
        .task { await load() }
    }

    // MARK: الغلاف
    private var hero: some View {
        GeometryReader { g in
            let y = g.frame(in: .global).minY
            let stretch = max(0, y)
            ZStack(alignment: .bottom) {
                RemoteImage(url: backdrop, maxPixel: 1100)
                    .frame(width: g.size.width, height: 470 + stretch).clipped()
                LinearGradient(stops: [.init(color: .clear, location: 0.3), .init(color: palette.deep.opacity(0.75), location: 0.75), .init(color: palette.deep, location: 1)], startPoint: .top, endPoint: .bottom)
            }
            .frame(width: g.size.width, height: 470 + stretch)
            .offset(y: -stretch)
        }.frame(height: 470)
    }

    // MARK: العنوان والمعلومات
    private var titleBlock: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(item.name).font(.system(size: 32, weight: .black)).foregroundColor(.white).lineLimit(3)
                .shadow(color: .black.opacity(0.7), radius: 10, y: 3)
            HStack(spacing: 10) {
                if !ratingText.isEmpty { Label(ratingText, systemImage: "star.fill").font(.system(size: 14, weight: .bold)).foregroundColor(.gold).labelStyle(.titleAndIcon) }
                if !details.year.isEmpty { Text(details.year).font(.system(size: 14, weight: .semibold)).foregroundColor(.white.opacity(0.8)) }
                if !details.duration.isEmpty { Text(details.duration).font(.system(size: 14, weight: .semibold)).foregroundColor(.white.opacity(0.8)) }
                Text(item.kind == .series ? "مسلسل" : "فيلم").font(.system(size: 11, weight: .bold)).foregroundColor(.white)
                    .padding(.horizontal, 8).padding(.vertical, 3).glassCapsule(interactive: false)
            }
            if !genres.isEmpty {
                Text(genres.joined(separator: "  •  ")).font(.system(size: 13, weight: .medium)).foregroundColor(palette.main.opacity(0.95))
            }
        }
    }

    // MARK: الأزرار
    private var actions: some View {
        VStack(spacing: 12) {
            Button {
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                if item.kind == .movie { store.playMovie(item) } else if let e = nextEpisode { store.playEpisode(e, series: item) }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "play.fill")
                    Text(playLabel).font(.system(size: 18, weight: .bold))
                }
                .foregroundColor(palette.deep).frame(maxWidth: .infinity).padding(.vertical, 15)
                .background(Color.white).clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .buttonStyle(PressStyle())
            .disabled(item.kind == .series && nextEpisode == nil)

            if let line = endsLine {
                Label(line, systemImage: "clock").font(.system(size: 13, weight: .semibold)).foregroundColor(.white.opacity(0.8))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }

            if let f = resumeFraction, f > 0.02 {
                VStack(alignment: .leading, spacing: 4) {
                    GeometryReader { g in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.white.opacity(0.18))
                            Capsule().fill(palette.main).frame(width: g.size.width * f)
                        }
                    }.frame(height: 4)
                }
            }

            HStack(spacing: 12) {
                Button { withAnimation { store.toggleFav(item) } } label: {
                    VStack(spacing: 4) {
                        Image(systemName: store.isFav(item) ? "checkmark" : "plus").font(.system(size: 20, weight: .semibold))
                        Text("قائمتي").font(.system(size: 11, weight: .semibold))
                    }.foregroundColor(.white).frame(maxWidth: .infinity).padding(.vertical, 10).glass(radius: 14, interactive: true)
                }.buttonStyle(PressStyle())
                if !details.trailer.isEmpty {
                    Button {
                        let t = details.trailer
                        if let u = URL(string: t.hasPrefix("http") ? t : "https://www.youtube.com/watch?v=" + t) { openURL(u) }
                    } label: {
                        VStack(spacing: 4) {
                            Image(systemName: "film").font(.system(size: 20, weight: .semibold))
                            Text("المقطع").font(.system(size: 11, weight: .semibold))
                        }.foregroundColor(.white).frame(maxWidth: .infinity).padding(.vertical, 10).glass(radius: 14, interactive: true)
                    }.buttonStyle(PressStyle())
                }
            }
        }
    }

    /// «المدة 2س 9د · لو بدأت الآن تنتهي 6:12 م»
    private var endsLine: String? {
        let durText = item.kind == .movie ? details.duration : (nextEpisode?.duration ?? "")
        guard let mins = Fmt.minutes(durText) else { return nil }
        let key = item.kind == .movie ? item.key : (nextEpisode?.key ?? "")
        let frac = store.fraction(key)
        let remainSec = Double(mins) * 60 * (frac > 0.02 && frac < 0.95 ? (1 - frac) : 1)
        let head = frac > 0.02 && frac < 0.95 ? "متبقي \(Fmt.hm(remainSec))" : "المدة \(Fmt.hm(Double(mins) * 60))"
        return "\(head) · لو بدأت الآن تنتهي \(Fmt.endsAt(remaining: remainSec))"
    }

    private var resumeFraction: Double? {
        item.kind == .movie ? store.fraction(item.key) : nextEpisode.map { store.fraction($0.key) }
    }
    private var playLabel: String {
        if item.kind == .movie { return store.fraction(item.key) > 0.02 ? "أكمل المشاهدة" : "تشغيل" }
        guard let e = nextEpisode else { return loaded ? "لا توجد حلقات" : "جارٍ التحميل…" }
        let tag = "م\(e.season) · ح\(e.num)"
        return store.fraction(e.key) > 0.02 && store.fraction(e.key) < 0.92 ? "أكمل \(tag)" : "تشغيل \(tag)"
    }

    // MARK: القصة
    @ViewBuilder private var plotBlock: some View {
        if !details.plot.isEmpty {
            VStack(alignment: .leading, spacing: 6) {
                Text(details.plot).font(.system(size: 15)).foregroundColor(Color.white.opacity(0.88)).lineSpacing(5)
                    .lineLimit(plotOpen ? nil : 4)
                if details.plot.count > 160 {
                    Button(plotOpen ? "أقل" : "المزيد") { withAnimation(.easeInOut(duration: 0.25)) { plotOpen.toggle() } }
                        .font(.system(size: 14, weight: .bold)).foregroundColor(palette.main)
                }
            }
        } else if !loaded { ProgressView().tint(.white).frame(maxWidth: .infinity) }
    }

    private var castBlock: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("طاقم العمل").font(.system(size: 13, weight: .bold)).foregroundColor(palette.main)
            Text(details.cast).font(.system(size: 14)).foregroundColor(.white.opacity(0.75)).lineSpacing(3)
        }
    }

    // MARK: المواسم والحلقات
    @ViewBuilder private var seriesBlock: some View {
        let seasons = info.seasons.keys.sorted()
        let eps = info.seasons[season] ?? []
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("الحلقات").font(.system(size: 20, weight: .heavy)).foregroundColor(.white)
                Spacer()
                if seasons.count > 1 {
                    Menu {
                        ForEach(seasons, id: \.self) { s in
                            Button { withAnimation(.easeInOut(duration: 0.25)) { season = s } } label: {
                                Label("الموسم \(s)", systemImage: s == season ? "checkmark" : "tv")
                            }
                        }
                    } label: {
                        HStack(spacing: 6) { Text("الموسم \(season)"); Image(systemName: "chevron.down").font(.system(size: 11, weight: .bold)) }
                            .font(.system(size: 14, weight: .bold)).foregroundColor(.white).padding(.horizontal, 14).padding(.vertical, 8).glassCapsule()
                    }
                } else if let s = seasons.first {
                    Text("الموسم \(s)").font(.system(size: 14, weight: .semibold)).foregroundColor(.white.opacity(0.7))
                }
            }
            if !loaded { ProgressView().tint(.white).frame(maxWidth: .infinity).padding(.vertical, 20) }
            LazyVStack(spacing: 12) {
                ForEach(eps) { e in episodeRow(e) }
            }.id(season)
        }.padding(.top, 6)
    }

    private func episodeRow(_ e: Episode) -> some View {
        let f = store.fraction(e.key)
        let isNext = nextEpisode?.id == e.id
        return Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            store.playEpisode(e, series: item)
        } label: {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .center, spacing: 12) {
                    ZStack {
                        RemoteImage(url: e.image.isEmpty ? item.image : e.image).frame(width: 144, height: 81).clipped()
                        Image(systemName: "play.fill").font(.system(size: 14)).foregroundColor(.white).frame(width: 34, height: 34).glassCircle(interactive: false)
                        if f > 0.01 {
                            VStack { Spacer(); GeometryReader { g in
                                ZStack(alignment: .leading) { Rectangle().fill(Color.black.opacity(0.55)); Rectangle().fill(palette.main).frame(width: g.size.width * f) }
                            }.frame(height: 3) }
                        }
                    }
                    .frame(width: 144, height: 81)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(e.num). " + e.title).font(.system(size: 15, weight: .bold)).foregroundColor(.white).lineLimit(2).multilineTextAlignment(.leading)
                        HStack(spacing: 6) {
                            if !e.duration.isEmpty { Text(e.duration).font(.system(size: 12)).foregroundColor(.white.opacity(0.6)) }
                            if isNext { Text("التالية").font(.system(size: 10, weight: .heavy)).foregroundColor(palette.deep).padding(.horizontal, 7).padding(.vertical, 2).background(palette.main).clipShape(Capsule()) }
                        }
                    }
                    Spacer(minLength: 0)
                    if f > 0.92 { Image(systemName: "checkmark.circle.fill").foregroundColor(.green).font(.system(size: 20)) }
                }
                if !e.plot.isEmpty {
                    Text(e.plot).font(.system(size: 13)).foregroundColor(.white.opacity(0.65)).lineLimit(3).lineSpacing(2).multilineTextAlignment(.leading)
                }
            }
            .padding(10).cardFill(radius: 16)
        }.buttonStyle(PressStyle())
    }

    // MARK: مشابه
    @ViewBuilder private var similar: some View {
        let rel = (store.byCat[item.kind]?[item.cat] ?? []).filter { $0.key != item.key }
        PosterRow(title: "أعمال مشابهة", items: Array(rel.prefix(24)))
    }

    private func load() async {
        guard let api = store.api else { return }
        if item.kind == .series {
            if let s = try? await api.seriesInfo(item.id) {
                info = s; details = s.details
                season = s.seasons.keys.sorted().first ?? 1
            }
        } else if let d = try? await api.movieDetails(item.id) { details = d }
        if !details.backdrop.isEmpty { await palette.load(details.backdrop) }
        withAnimation { loaded = true }
        if item.kind == .series, let n = nextEpisode, info.seasons.keys.contains(n.season) { season = n.season }
    }
}
