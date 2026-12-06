import SwiftUI

struct BrowseView: View {
    @EnvironmentObject var store: Store
    let kind: Kind
    @State private var sel = "recent"
    @State private var q = ""

    private var items: [Item] {
        if q.count >= 2 { return store.search(q, kinds: [kind]) }
        switch sel {
        case "recent": return store.recentAdded[kind] ?? []
        case "top": return Array((store.lists[kind] ?? []).filter { $0.rating > 0 }.sorted { $0.rating > $1.rating }.prefix(150))
        case "all": return Array((store.lists[kind] ?? []).prefix(600))
        default: return store.byCat[kind]?[sel] ?? []
        }
    }

    var body: some View {
        ZStack {
            Backdrop()
            VStack(spacing: 8) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        Chip(text: "الجديد", selected: sel == "recent") { sel = "recent" }
                        Chip(text: "الأعلى ★", selected: sel == "top") { sel = "top" }
                        Chip(text: "الكل", selected: sel == "all") { sel = "all" }
                        ForEach(store.cats[kind] ?? []) { c in Chip(text: c.name, selected: sel == c.id) { sel = c.id } }
                    }.padding(.horizontal, 16)
                }.padding(.top, 6)

                if store.loading.contains(kind) && (store.lists[kind] ?? []).isEmpty {
                    Spacer(); ProgressView("جارٍ التحميل…").tint(.white); Spacer()
                } else {
                    ScrollView {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 12)], spacing: 16) {
                            ForEach(items, id: \.key) { it in
                                NavigationLink(value: it) { PosterCard(item: it, width: 104) }.buttonStyle(.plain)
                            }
                        }.padding(16)
                        if items.isEmpty { Text("لا توجد عناصر").foregroundColor(.dim).padding(.top, 40) }
                    }
                }
            }
        }
        .navigationTitle(kind.title).navigationBarTitleDisplayMode(.large)
        .searchable(text: $q, prompt: "ابحث في " + kind.title)
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
    }
}

struct LiveView: View {
    @EnvironmentObject var store: Store
    @State private var sel = ""
    @State private var q = ""

    private var channels: [Item] {
        if q.count >= 2 { return store.search(q, kinds: [.live]) }
        if sel.isEmpty { return Array((store.lists[.live] ?? []).prefix(300)) }
        return store.byCat[.live]?[sel] ?? []
    }

    var body: some View {
        ZStack {
            Backdrop()
            VStack(spacing: 8) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        Chip(text: "الكل", selected: sel.isEmpty) { sel = "" }
                        ForEach(store.cats[.live] ?? []) { c in Chip(text: c.name, selected: sel == c.id) { sel = c.id } }
                    }.padding(.horizontal, 16)
                }.padding(.top, 6)
                if store.loading.contains(.live) && (store.lists[.live] ?? []).isEmpty {
                    Spacer(); ProgressView("جارٍ التحميل…").tint(.white); Spacer()
                } else {
                    List {
                        ForEach(channels, id: \.key) { ch in
                            Button { store.playLive(ch) } label: {
                                HStack(spacing: 12) {
                                    RemoteImage(url: ch.image).frame(width: 56, height: 40).clipShape(RoundedRectangle(cornerRadius: 8))
                                    Text(ch.name).font(.system(size: 16, weight: .semibold)).foregroundColor(.white).lineLimit(1)
                                    Spacer()
                                    Image(systemName: "play.circle.fill").foregroundColor(.accent2)
                                }
                            }
                            .listRowBackground(Color.white.opacity(0.06))
                            .swipeActions { Button { store.toggleFav(ch) } label: { Label("قائمتي", systemImage: "heart") }.tint(.accent2) }
                        }
                    }.listStyle(.plain).scrollContentBackground(.hidden)
                }
            }
        }
        .navigationTitle("مباشر").navigationBarTitleDisplayMode(.large)
        .searchable(text: $q, prompt: "ابحث عن قناة")
    }
}

struct MoreView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var updater: Updater
    @State private var confirmOut = false

    var body: some View {
        ZStack {
            Backdrop()
            List {
                Section("قائمتي") {
                    if store.favorites.isEmpty { Text("لا توجد عناصر في قائمتك بعد").foregroundColor(.dim) }
                    ForEach(store.favorites, id: \.key) { it in
                        if it.kind == .live {
                            Button { store.playLive(it) } label: { Label(it.name, systemImage: "dot.radiowaves.left.and.right") }
                        } else {
                            NavigationLink(value: it) { Label(it.name, systemImage: it.kind == .series ? "play.rectangle.on.rectangle" : "film") }
                        }
                    }
                }.listRowBackground(Color.white.opacity(0.06))
                Section("التطبيق") {
                    LabeledContent("النسخة", value: String(Updater.current))
                    if updater.hasUpdate {
                        Button { if let u = updater.url { UIApplication.shared.open(u) } } label: { Label("تنزيل التحديث (نسخة \(updater.latest))", systemImage: "arrow.down.circle.fill") }
                    }
                    Button { Task { await updater.check(silent: false) } } label: { Label(updater.checking ? "جارٍ التحقق…" : "التحقق من التحديث", systemImage: "arrow.triangle.2.circlepath") }
                    if let m = updater.message { Text(m).font(.system(size: 13)).foregroundColor(.dim) }
                }.listRowBackground(Color.white.opacity(0.06))
                Section("الاشتراك") {
                    if let a = store.account { LabeledContent("المستخدم", value: a.user); LabeledContent("السيرفر", value: a.server) }
                    if let i = store.info {
                        if !i.status.isEmpty { LabeledContent("الحالة", value: i.status) }
                        if !i.expires.isEmpty { LabeledContent("ينتهي", value: i.expires) }
                        if !i.maxConnections.isEmpty { LabeledContent("الأجهزة المتزامنة", value: i.maxConnections) }
                    }
                    Button { store.reload() } label: { Label("تحديث المحتوى", systemImage: "arrow.clockwise") }
                    Button(role: .destructive) { confirmOut = true } label: { Label("تسجيل الخروج", systemImage: "rectangle.portrait.and.arrow.right") }
                }.listRowBackground(Color.white.opacity(0.06))
            }
            .scrollContentBackground(.hidden)
        }
        .navigationTitle("المزيد")
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
        .confirmationDialog("تسجيل الخروج؟", isPresented: $confirmOut) { Button("خروج", role: .destructive) { store.signOut() } }
    }
}
