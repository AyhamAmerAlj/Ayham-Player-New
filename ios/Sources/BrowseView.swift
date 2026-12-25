import SwiftUI

struct BrowseView: View {
    @EnvironmentObject var store: Store
    let kind: Kind
    @State private var sel = "rows"
    @State private var sort = 0

    private var heroItems: [Item] {
        Array((store.recentAdded[kind] ?? []).filter { !$0.image.isEmpty && $0.rating >= 5 }.prefix(6))
    }
    private var gridItems: [Item] {
        let base = baseItems
        switch sort {
        case 1: return base.sorted { $0.added > $1.added }
        case 2: return base.sorted { $0.rating > $1.rating }
        case 3: return base.sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
        default: return base
        }
    }
    private var baseItems: [Item] {
        switch sel {
        case "recent": return store.recentAdded[kind] ?? []
        case "top": return store.topRated[kind] ?? []
        case "all": return Array((store.lists[kind] ?? []).prefix(600))
        default: return store.byCat[kind]?[sel] ?? []
        }
    }
    private var continueItems: [Item] { store.recent.filter { $0.kind == kind } }

    var body: some View {
        ZStack {
            Backdrop()
            if store.loading.contains(kind) && (store.lists[kind] ?? []).isEmpty {
                ProgressView("جارٍ التحميل…").tint(.white)
            } else {
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 22) {
                        if sel == "rows" {
                            if !heroItems.isEmpty { HeroCarousel(items: heroItems, height: 540) }
                            chips.padding(.top, heroItems.isEmpty ? 90 : -14)
                            PosterRow(title: "تابع المشاهدة", items: continueItems)
                            TopRow(title: "الأعلى 10 · " + kind.title, items: Array((store.topRated[kind] ?? []).prefix(10)))
                            PosterRow(title: "أُضيف حديثًا", items: Array((store.recentAdded[kind] ?? []).prefix(30)))
                            ForEach((store.cats[kind] ?? []).prefix(14)) { c in
                                PosterRow(title: c.name, items: Array((store.byCat[kind]?[c.id] ?? []).prefix(24)))
                            }
                        } else {
                            HStack {
                                Text(kind.title).font(.system(size: 34, weight: .black)).foregroundColor(.white)
                                Spacer()
                                Menu {
                                    ForEach(Array(["الافتراضي", "الأحدث", "الأعلى تقييمًا", "أبجدي"].enumerated()), id: \.offset) { i, t in
                                        Button { sort = i } label: { Label(t, systemImage: sort == i ? "checkmark" : "arrow.up.arrow.down") }
                                    }
                                } label: {
                                    Label("ترتيب", systemImage: "arrow.up.arrow.down").font(.system(size: 14, weight: .semibold)).foregroundColor(.white)
                                        .padding(.horizontal, 14).padding(.vertical, 8).glassCapsule()
                                }
                            }.padding(.horizontal, 16).padding(.top, 84)
                            chips
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 108), spacing: 12)], spacing: 18) {
                                ForEach(gridItems, id: \.key) { it in
                                    NavigationLink(value: it) { PosterCard(item: it, width: 108) }.buttonStyle(PressStyle())
                                }
                            }.padding(.horizontal, 16)
                            if gridItems.isEmpty { Text("لا توجد عناصر").foregroundColor(.dim).frame(maxWidth: .infinity).padding(.top, 40) }
                        }
                    }.padding(.bottom, 40)
                }.ignoresSafeArea(edges: .top)
            }
        }
        .toolbarBackground(.hidden, for: .navigationBar)
        .navigationDestination(for: Item.self) { DetailView(item: $0) }
    }

    private var chips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Chip(text: "الرئيسية", selected: sel == "rows") { withAnimation(.easeInOut(duration: 0.2)) { sel = "rows" } }
                Chip(text: "الجديد", selected: sel == "recent") { sel = "recent" }
                Chip(text: "الأعلى ★", selected: sel == "top") { sel = "top" }
                Chip(text: "الكل", selected: sel == "all") { sel = "all" }
                ForEach(store.cats[kind] ?? []) { c in Chip(text: c.name, selected: sel == c.id) { sel = c.id } }
            }.padding(.horizontal, 16)
        }
    }
}

struct LiveTile: View {
    @EnvironmentObject var store: Store
    let ch: Item
    var body: some View {
        Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); store.playLive(ch) } label: {
            VStack(spacing: 8) {
                ZStack(alignment: .topTrailing) {
                    RemoteImage(url: ch.image, maxPixel: 220, fit: true)
                        .padding(14).frame(maxWidth: .infinity).aspectRatio(1.25, contentMode: .fit)
                        .background(Color.white.opacity(0.07))
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color.white.opacity(0.1), lineWidth: 1))
                    if store.isFav(ch) { Image(systemName: "heart.fill").font(.system(size: 11)).foregroundColor(.accent2).padding(7) }
                }
                Text(ch.name).font(.system(size: 12, weight: .semibold)).foregroundColor(.white).lineLimit(2).multilineTextAlignment(.center).frame(height: 32, alignment: .top)
            }
        }
        .buttonStyle(PressStyle())
        .contextMenu {
            Button { store.toggleFav(ch) } label: { Label(store.isFav(ch) ? "إزالة من المفضلة" : "إضافة للمفضلة", systemImage: store.isFav(ch) ? "heart.slash" : "heart") }
        }
    }
}

struct LiveRow: View {
    @EnvironmentObject var store: Store
    let title: String
    let items: [Item]
    var body: some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: title)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(spacing: 12) {
                        ForEach(items, id: \.key) { ch in LiveTile(ch: ch).frame(width: 112) }
                    }.padding(.horizontal, 16)
                }
            }
        }
    }
}

struct LiveView: View {
    @EnvironmentObject var store: Store
    @State private var sel = ""
    @State private var q = ""

    private var channels: [Item] {
        if q.count >= 2 { return store.search(q, kinds: [.live]) }
        if sel.isEmpty { return Array((store.lists[.live] ?? []).prefix(1500)) }
        return store.byCat[.live]?[sel] ?? []
    }
    private var favLive: [Item] { store.favorites.filter { $0.kind == .live } }

    var body: some View {
        ZStack {
            Backdrop()
            if store.loading.contains(.live) && (store.lists[.live] ?? []).isEmpty {
                ProgressView("جارٍ التحميل…").tint(.white)
            } else {
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 20) {
                        if q.count < 2 {
                            LiveRow(title: "المفضلة", items: favLive)
                            LiveRow(title: "شاهدتها مؤخرًا", items: store.recentLive)
                        }
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Chip(text: "الكل", selected: sel.isEmpty) { sel = "" }
                                ForEach(store.cats[.live] ?? []) { c in Chip(text: c.name, selected: sel == c.id) { sel = c.id } }
                            }.padding(.horizontal, 16)
                        }
                        HStack {
                            SectionTitle(text: q.count >= 2 ? "نتائج البحث" : (store.cats[.live]?.first { $0.id == sel }?.name ?? "كل القنوات"))
                            Text("\(channels.count)").font(.system(size: 13, weight: .bold)).foregroundColor(.dim).padding(.trailing, 16)
                        }
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 12)], spacing: 14) {
                            ForEach(channels, id: \.key) { ch in LiveTile(ch: ch) }
                        }.padding(.horizontal, 16)
                        if channels.isEmpty { Text("لا توجد قنوات").foregroundColor(.dim).frame(maxWidth: .infinity).padding(.top, 30) }
                    }.padding(.bottom, 30)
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
    @AppStorage("theme") private var themeID = "original"
    @AppStorage("snow") private var snowOn = true
    @AppStorage("xmas_icon_pref") private var xmasIcon = true
    @State private var iconMsg = ""
    @AppStorage("uiSound") private var soundOn = true
    @AppStorage("uiSoundPack") private var pack = 0
    @State private var confirmOut = false

    var body: some View {
        ZStack {
            Backdrop()
            List {
                Section {
                    NavigationLink { ProfilesView() } label: {
                        HStack(spacing: 14) {
                            AvatarView(profile: store.activeProfile, size: 54)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(store.activeProfile.name).font(.system(size: 18, weight: .bold)).foregroundColor(.white)
                                Text("إدارة الملفات الشخصية والصور").font(.system(size: 12)).foregroundColor(.dim)
                            }
                        }
                    }
                }.listRowBackground(Color.white.opacity(0.06))

                Section("الثيم") {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 14) {
                            ForEach(Themes.all) { t in
                                Button { themeID = t.id; Sound.shared.click() } label: {
                                    VStack(spacing: 6) {
                                        Circle().fill(LinearGradient(colors: [t.accent, t.accent2], startPoint: .topLeading, endPoint: .bottomTrailing))
                                            .frame(width: 52, height: 52)
                                            .overlay(Circle().stroke(Color.white, lineWidth: themeID == t.id ? 3 : 0).padding(-4))
                                            .overlay(Image(systemName: "checkmark").foregroundColor(.white).opacity(themeID == t.id ? 1 : 0))
                                        Text(t.name).font(.system(size: 11, weight: .semibold)).foregroundColor(.white)
                                    }
                                }.buttonStyle(.plain)
                            }
                        }.padding(.vertical, 8).padding(.horizontal, 4)
                    }
                }.listRowBackground(Color.white.opacity(0.06))

                if XmasSeason.active {
                    Section("الكرسمس") {
                        Toggle("❄ الثلج المتساقط", isOn: $snowOn).tint(.accent2)
                        Toggle("🎅 أيقونة الكرسمس", isOn: $xmasIcon).tint(.accent2)
                            .onChange(of: xmasIcon) { _ in XmasSeason.syncIcon { e in iconMsg = e ?? "" } }
                        if !iconMsg.isEmpty { Text(iconMsg).font(.system(size: 12)).foregroundColor(.dim) }
                    }.listRowBackground(Color.white.opacity(0.06))
                }

                Section("الصوت") {
                    Toggle("أصوات النقر والتنقّل", isOn: $soundOn).tint(.accent2)
                    if soundOn {
                        Picker("نغمة النقر", selection: $pack) {
                            Text("زجاج").tag(0); Text("غَيم").tag(1); Text("مطر").tag(2)
                        }.pickerStyle(.segmented)
                        .onChange(of: pack) { v in Sound.shared.preview(v) }
                    }
                }.listRowBackground(Color.white.opacity(0.06))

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

                Section {
                    VStack(spacing: 6) {
                        Text("By Ayham Group").font(.system(size: 20, weight: .light, design: .serif)).italic().tracking(1.5)
                            .foregroundStyle(LinearGradient(colors: [.white, .accent2], startPoint: .leading, endPoint: .trailing))
                        Text("صُنع بكُل حُب في الأنبار").font(.custom("Cairo-Regular", size: 12)).foregroundColor(.white.opacity(0.7))
                    }.frame(maxWidth: .infinity).padding(.vertical, 8)
                }.listRowBackground(Color.clear)
            }
            .scrollContentBackground(.hidden)
        }
        .navigationTitle("الإعدادات").navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("تسجيل الخروج؟", isPresented: $confirmOut) { Button("خروج", role: .destructive) { store.signOut() } }
    }
}
