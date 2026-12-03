import SwiftUI

struct HomeView: View {
    @EnvironmentObject var store: Store
    @State private var showSearch = false

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    let heroItems = Array((store.recentAdded[.movie] ?? []).filter { !$0.image.isEmpty }.prefix(4)) + Array((store.recentAdded[.series] ?? []).filter { !$0.image.isEmpty }.prefix(3))
                    if !heroItems.isEmpty { HeroCarousel(items: heroItems) }
                    else if !store.loading.isEmpty { ProgressView("جارٍ تحميل المحتوى…").tint(.white).frame(maxWidth: .infinity).padding(.top, 80) }

                    PosterRow(title: "تابع المشاهدة", items: store.recent)
                    PosterRow(title: "قائمتي", items: store.favorites.filter { $0.kind != .live })
                    PosterRow(title: "أُضيف حديثًا · أفلام", items: Array((store.recentAdded[.movie] ?? []).prefix(30)))
                    PosterRow(title: "أُضيف حديثًا · مسلسلات", items: Array((store.recentAdded[.series] ?? []).prefix(30)))
                    PosterRow(title: "الأعلى تقييمًا · أفلام", items: Array((store.lists[.movie] ?? []).filter { $0.rating > 0 }.sorted { $0.rating > $1.rating }.prefix(30)))
                }
                .padding(.bottom, 30)
            }
        }
        .navigationTitle("Ayham Player")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarLeading) {
                Button { showSearch = true } label: { Image(systemName: "magnifyingglass") }
            }
        }
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
        .sheet(isPresented: $showSearch) { NavigationStack { SearchView().navigationDestination(for: Item.self) { DetailView(item: $0) } } }
    }
}

struct HeroCarousel: View {
    @EnvironmentObject var store: Store
    let items: [Item]
    @State private var page = 0
    private let timer = Timer.publish(every: 6, on: .main, in: .common).autoconnect()

    var body: some View {
        TabView(selection: $page) {
            ForEach(Array(items.enumerated()), id: \.element.key) { i, it in
                NavigationLink(value: it) {
                    ZStack(alignment: .bottomLeading) {
                        RemoteImage(url: it.image).frame(height: 420).clipped()
                        LinearGradient(colors: [.clear, Color.bg.opacity(0.55), Color.bg], startPoint: .center, endPoint: .bottom)
                        VStack(alignment: .leading, spacing: 8) {
                            HStack(spacing: 8) {
                                Text(it.kind == .series ? "مسلسل" : "فيلم").font(.system(size: 12, weight: .bold)).foregroundColor(.white)
                                    .padding(.horizontal, 10).padding(.vertical, 3)
                                    .background(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing)).clipShape(Capsule())
                                if it.rating > 0 { Text("★ " + String(format: "%.1f", it.rating)).font(.system(size: 14, weight: .bold)).foregroundColor(.gold) }
                            }
                            Text(it.name).font(.system(size: 26, weight: .black)).foregroundColor(.white).lineLimit(2).shadow(color: .black, radius: 8, y: 3)
                            HStack(spacing: 10) {
                                Label("التفاصيل", systemImage: "info.circle").font(.system(size: 14, weight: .bold)).foregroundColor(.white)
                                    .padding(.horizontal, 16).padding(.vertical, 8).background(Color.white.opacity(0.22)).clipShape(Capsule())
                            }
                        }.padding(18).padding(.bottom, 26)
                    }
                }.buttonStyle(.plain).tag(i)
            }
        }
        .tabViewStyle(.page(indexDisplayMode: .always))
        .frame(height: 430)
        .onReceive(timer) { _ in withAnimation { page = (page + 1) % max(items.count, 1) } }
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
