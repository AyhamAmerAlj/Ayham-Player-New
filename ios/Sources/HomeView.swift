import SwiftUI

struct HomeView: View {
    @EnvironmentObject var store: Store
    @State private var showSearch = false

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    let heroItems = Array((store.recentAdded[.movie] ?? []).filter { !$0.image.isEmpty }.prefix(4)) + Array((store.recentAdded[.series] ?? []).filter { !$0.image.isEmpty }.prefix(3))
                    if !heroItems.isEmpty { HeroCarousel(items: heroItems) }
                    else if !store.loading.isEmpty { ProgressView("جارٍ تحميل المحتوى…").tint(.white).frame(maxWidth: .infinity).padding(.top, 80) }

                    PosterRow(title: "تابع المشاهدة", items: store.recent)
                    PosterRow(title: "قائمتي", items: store.favorites.filter { $0.kind != .live })
                    TopRow(title: "الأعلى 10 · أفلام", items: Array((store.lists[.movie] ?? []).filter { $0.rating > 0 && !$0.image.isEmpty }.sorted { $0.rating > $1.rating }.prefix(10)))
                    PosterRow(title: "أُضيف حديثًا · أفلام", items: Array((store.recentAdded[.movie] ?? []).prefix(30)))
                    PosterRow(title: "أُضيف حديثًا · مسلسلات", items: Array((store.recentAdded[.series] ?? []).prefix(30)))
                    TopRow(title: "الأعلى 10 · مسلسلات", items: Array((store.lists[.series] ?? []).filter { $0.rating > 0 && !$0.image.isEmpty }.sorted { $0.rating > $1.rating }.prefix(10)))
                }
                .padding(.bottom, 30)
            }.ignoresSafeArea(edges: .top)
        }
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .navigationBarLeading) {
                Button { showSearch = true } label: { Image(systemName: "magnifyingglass").foregroundColor(.white).frame(width: 38, height: 38).glassCircle() }
            }
        }
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
        .sheet(isPresented: $showSearch) { NavigationStack { SearchView().navigationDestination(for: Item.self) { DetailView(item: $0) } } }
    }
}

struct HeroCarousel: View {
    @EnvironmentObject var store: Store
    let items: [Item]
    var height: CGFloat = 560
    @State private var page = 0
    private let timer = Timer.publish(every: 7, on: .main, in: .common).autoconnect()

    var body: some View {
        TabView(selection: $page) {
            ForEach(Array(items.enumerated()), id: \.element.key) { i, it in
                ZStack(alignment: .bottomLeading) {
                    NavigationLink(value: it) {
                        ZStack(alignment: .bottom) {
                            RemoteImage(url: it.image).frame(height: height).clipped()
                            LinearGradient(stops: [.init(color: .clear, location: 0.35), .init(color: Color.bg.opacity(0.7), location: 0.7), .init(color: Color.bg, location: 1)], startPoint: .top, endPoint: .bottom)
                        }
                    }.buttonStyle(.plain)

                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 8) {
                            Text(it.kind == .series ? "مسلسل" : "فيلم").font(.system(size: 12, weight: .bold)).foregroundColor(.white)
                                .padding(.horizontal, 10).padding(.vertical, 4).glassCapsule(interactive: false)
                            if it.rating > 0 { Text("★ " + String(format: "%.1f", it.rating)).font(.system(size: 14, weight: .bold)).foregroundColor(.gold) }
                        }
                        Text(it.name).font(.system(size: 30, weight: .black)).foregroundColor(.white).lineLimit(2)
                            .shadow(color: .black.opacity(0.8), radius: 10, y: 3).allowsHitTesting(false)
                        HStack(spacing: 10) {
                            if it.kind == .movie {
                                Button { UIImpactFeedbackGenerator(style: .medium).impactOccurred(); store.playMovie(it) } label: {
                                    Label("تشغيل", systemImage: "play.fill").font(.system(size: 17, weight: .bold))
                                        .foregroundColor(Color(hex: 0x1A0B33)).padding(.horizontal, 26).padding(.vertical, 12)
                                        .background(Color.white).clipShape(Capsule())
                                }.buttonStyle(PressStyle())
                            } else {
                                NavigationLink(value: it) {
                                    Label("المواسم", systemImage: "play.fill").font(.system(size: 17, weight: .bold))
                                        .foregroundColor(Color(hex: 0x1A0B33)).padding(.horizontal, 26).padding(.vertical, 12)
                                        .background(Color.white).clipShape(Capsule())
                                }.buttonStyle(PressStyle())
                            }
                            Button { store.toggleFav(it) } label: {
                                Label(store.isFav(it) ? "في قائمتي" : "قائمتي", systemImage: store.isFav(it) ? "checkmark" : "plus")
                                    .font(.system(size: 15, weight: .semibold)).foregroundColor(.white).padding(.horizontal, 18).padding(.vertical, 12).glassCapsule()
                            }.buttonStyle(PressStyle())
                        }
                    }.padding(18).padding(.bottom, 34)
                }.tag(i)
            }
        }
        .tabViewStyle(.page(indexDisplayMode: .always))
        .frame(height: height)
        .onReceive(timer) { _ in withAnimation(.easeInOut(duration: 0.6)) { page = (page + 1) % max(items.count, 1) } }
    }
}

struct SearchView: View {
    @EnvironmentObject var store: Store
    @Environment(\.dismiss) var dismiss
    @State private var q = ""
    @State private var results: [Item] = []

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 12)], spacing: 16) {
                    ForEach(results, id: \.key) { it in
                        if it.kind == .live {
                            Button { store.playLive(it) } label: { LiveCell(item: it) }.buttonStyle(.plain)
                        } else {
                            NavigationLink(value: it) { PosterCard(item: it, width: 104) }.buttonStyle(.plain)
                        }
                    }
                }.padding(16)
                if results.isEmpty && q.count >= 2 { Text("لا توجد نتائج").foregroundColor(.dim).padding(.top, 40) }
            }
        }
        .navigationTitle("بحث").navigationBarTitleDisplayMode(.inline)
        .searchable(text: $q, placement: .navigationBarDrawer(displayMode: .always), prompt: "ابحث عن فيلم أو مسلسل أو قناة")
        .onChange(of: q) { v in results = store.search(v) }
        .toolbar { ToolbarItem(placement: .navigationBarLeading) { Button("إغلاق") { dismiss() } } }
    }
}

struct LiveCell: View {
    let item: Item
    var body: some View {
        VStack(spacing: 6) {
            RemoteImage(url: item.image).frame(width: 90, height: 60).clipShape(RoundedRectangle(cornerRadius: 10))
            Text(item.name).font(.system(size: 11, weight: .semibold)).foregroundColor(.white).lineLimit(2).multilineTextAlignment(.center)
        }.frame(width: 104)
    }
}
