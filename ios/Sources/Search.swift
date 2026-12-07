import SwiftUI

struct SearchTab: View {
    @EnvironmentObject var store: Store
    @State private var q = ""
    @State private var scope = 0   // 0 الكل · 1 أفلام · 2 مسلسلات · 3 قنوات
    @State private var results: [Item] = []
    @State private var searching = false

    private var kinds: [Kind] { scope == 1 ? [.movie] : scope == 2 ? [.series] : scope == 3 ? [.live] : [.movie, .series, .live] }
    private func of(_ k: Kind) -> [Item] { results.filter { $0.kind == k } }

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 22) {
                    if q.trimmingCharacters(in: .whitespaces).count < 2 { idle } else { found }
                }.padding(.top, 8).padding(.bottom, 40)
            }
        }
        .navigationTitle("بحث").navigationBarTitleDisplayMode(.large)
        .searchable(text: $q, placement: .navigationBarDrawer(displayMode: .always), prompt: "فيلم، مسلسل أو قناة")
        .onSubmit(of: .search) { store.addSearch(q) }
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
        .task(id: "\(q)|\(scope)") {
            let text = q
            if text.trimmingCharacters(in: .whitespaces).count < 2 { results = []; searching = false; return }
            searching = true
            try? await Task.sleep(nanoseconds: 260_000_000)
            if Task.isCancelled { return }
            let r = await store.searchAsync(text, kinds: kinds)
            if Task.isCancelled { return }
            results = r; searching = false
        }
    }

    // الحالة الفارغة: عمليات البحث الأخيرة + مقترحات
    @ViewBuilder private var idle: some View {
        if !store.recentSearches.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    SectionTitle(text: "عمليات البحث الأخيرة")
                    Button("مسح") { store.clearSearches() }.font(.system(size: 13, weight: .semibold)).foregroundColor(.accent2).padding(.trailing, 16)
                }
                FlowChips(items: store.recentSearches) { q = $0 }
            }
        }
        PosterRow(title: "الأكثر رواجًا · أفلام", items: Array((store.topRated[.movie] ?? []).prefix(20)))
        PosterRow(title: "الأكثر رواجًا · مسلسلات", items: Array((store.topRated[.series] ?? []).prefix(20)))
        if store.recentSearches.isEmpty && (store.topRated[.movie] ?? []).isEmpty {
            VStack(spacing: 10) {
                Image(systemName: "magnifyingglass").font(.system(size: 44)).foregroundColor(.dim.opacity(0.6))
                Text("ابحث عن أي فيلم أو مسلسل أو قناة").foregroundColor(.dim)
            }.frame(maxWidth: .infinity).padding(.top, 80)
        }
    }

    @ViewBuilder private var found: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Chip(text: "الكل", selected: scope == 0) { scope = 0 }
                Chip(text: "أفلام", selected: scope == 1) { scope = 1 }
                Chip(text: "مسلسلات", selected: scope == 2) { scope = 2 }
                Chip(text: "قنوات", selected: scope == 3) { scope = 3 }
            }.padding(.horizontal, 16)
        }
        if searching && results.isEmpty { ProgressView().tint(.white).frame(maxWidth: .infinity).padding(.top, 40) }
        else if results.isEmpty { Text("لا توجد نتائج لـ «\(q)»").foregroundColor(.dim).frame(maxWidth: .infinity).padding(.top, 50) }
        resultGrid("أفلام", of(.movie))
        resultGrid("مسلسلات", of(.series))
        if !of(.live).isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "قنوات · \(of(.live).count)")
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 12)], spacing: 14) {
                    ForEach(of(.live), id: \.key) { LiveTile(ch: $0) }
                }.padding(.horizontal, 16)
            }
        }
    }

    @ViewBuilder private func resultGrid(_ title: String, _ items: [Item]) -> some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "\(title) · \(items.count)")
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 108), spacing: 12)], spacing: 18) {
                    ForEach(items, id: \.key) { it in
                        NavigationLink(value: it) { PosterCard(item: it, width: 108) }.buttonStyle(PressStyle())
                            .simultaneousGesture(TapGesture().onEnded { store.addSearch(q) })
                    }
                }.padding(.horizontal, 16)
            }
        }
    }
}

struct FlowChips: View {
    let items: [String]
    let tap: (String) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(items, id: \.self) { s in
                    Button { tap(s) } label: {
                        Label(s, systemImage: "clock.arrow.circlepath").font(.system(size: 14, weight: .medium)).foregroundColor(.white)
                            .padding(.horizontal, 14).padding(.vertical, 8).pillFill()
                    }.buttonStyle(PressStyle())
                }
            }.padding(.horizontal, 16)
        }
    }
}
