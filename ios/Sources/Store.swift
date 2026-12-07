import Foundation
import SwiftUI

@MainActor
final class Store: ObservableObject {
    @Published var account: Account?
    @Published var info: AccountInfo?
    @Published var lists: [Kind: [Item]] = [:]
    @Published var cats: [Kind: [Category]] = [:]
    @Published var byCat: [Kind: [String: [Item]]] = [:]
    @Published var recentAdded: [Kind: [Item]] = [:]
    @Published var topRated: [Kind: [Item]] = [:]
    @Published var recentLive: [Item] = []
    @Published var recentSearches: [String] = []
    @Published var profiles: [Profile] = []
    @Published var activeID: String = "main"
    @Published var loading: Set<Kind> = []
    @Published var favorites: [Item] = []
    @Published var recent: [Item] = []
    @Published var progress: [String: Prog] = [:]
    @Published var playRequest: PlayRequest?
    @Published var knownHosts: [String] = []

    private let ud = UserDefaults.standard

    private static let userKeys: Set<String> = ["favorites", "recent", "recentLive", "progress", "recentSearches"]
    private func pk(_ key: String) -> String { Store.userKeys.contains(key) && activeID != "main" ? "\(activeID).\(key)" : key }

    var activeProfile: Profile { profiles.first { $0.id == activeID } ?? profiles.first ?? Profile(id: "main", name: "أنا", avatar: 0) }

    init() {
        profiles = load("profiles") ?? [Profile(id: "main", name: "أنا", avatar: 0)]
        if profiles.isEmpty { profiles = [Profile(id: "main", name: "أنا", avatar: 0)] }
        activeID = ud.string(forKey: "activeProfile") ?? "main"
        if !profiles.contains(where: { $0.id == activeID }) { activeID = profiles[0].id }
        account = load("account")
        info = load("info")
        favorites = load("favorites") ?? []
        recent = load("recent") ?? []
        recentLive = load("recentLive") ?? []
        recentSearches = load("recentSearches") ?? []
        progress = load("progress") ?? [:]
        knownHosts = load("hosts") ?? []
        if account != nil { Task { await loadAll() } }
    }

    private func load<T: Decodable>(_ key: String) -> T? {
        guard let d = ud.data(forKey: pk(key)) else { return nil }
        return try? JSONDecoder().decode(T.self, from: d)
    }
    private func save<T: Encodable>(_ key: String, _ v: T) {
        if let d = try? JSONEncoder().encode(v) { ud.set(d, forKey: pk(key)) }
    }

    var api: XtreamAPI? { account.map { XtreamAPI(acc: $0) } }

    // MARK: الدخول
    /// server == nil: دخول بالاسم والرمز فقط (يجرّب السيرفرات المحفوظة). يرجع رسالة خطأ أو nil عند النجاح.
    func signIn(server: String?, user: String, pass: String) async -> String? {
        let u = user.trimmingCharacters(in: .whitespacesAndNewlines)
        let p = pass.trimmingCharacters(in: .whitespacesAndNewlines)
        if u.isEmpty || p.isEmpty { return "عبّي كل الحقول" }
        var hosts: [String]
        if let s = server { hosts = [XtreamAPI.normalize(s)] } else {
            hosts = knownHosts
            if hosts.isEmpty { return "لا يوجد سيرفر محفوظ بعد: سجّل مرة واحدة بالهوست، وبعدها يكفيك الاسم والرمز" }
        }
        var wrong = false
        var lastErr = "تعذّر الاتصال بالسيرفر، تأكد من الإنترنت وحاول مجددًا"
        for h in hosts where !h.isEmpty {
            let acc = Account(server: h, user: u, pass: p)
            do {
                let inf = try await XtreamAPI(acc: acc).login()
                account = acc; info = inf
                save("account", acc); save("info", inf)
                knownHosts = ([h] + knownHosts).reduce(into: [String]()) { if !$0.contains($1) { $0.append($1) } }
                save("hosts", Array(knownHosts.prefix(8)))
                Task { await loadAll() }
                return nil
            } catch {
                if let e = error as? APIError, case .wrongCreds = e { wrong = true }
                else if server != nil { lastErr = error.localizedDescription }
            }
        }
        return wrong ? "اسم المستخدم أو كلمة المرور غير صحيحة" : lastErr
    }

    func signOut() {
        account = nil; info = nil
        ud.removeObject(forKey: "account"); ud.removeObject(forKey: "info")
        lists = [:]; cats = [:]; byCat = [:]; recentAdded = [:]; topRated = [:]
    }

    // MARK: تحميل الأقسام
    func loadAll() async {
        guard let api = api else { return }
        for k in Kind.allCases { loading.insert(k) }
        await withTaskGroup(of: Void.self) { g in
            for k in Kind.allCases {
                g.addTask { [weak self] in
                    let c = (try? await api.categories(k)) ?? []
                    let l = (try? await api.list(k)) ?? []
                    var grouped: [String: [Item]] = [:]
                    for it in l { grouped[it.cat, default: []].append(it) }
                    let recent = Array(l.sorted { $0.added > $1.added }.prefix(60))
                    let top = Array(l.filter { $0.rating > 0 && !$0.image.isEmpty }.sorted { $0.rating > $1.rating }.prefix(150))
                    await MainActor.run {
                        guard let self = self else { return }
                        self.cats[k] = c; self.lists[k] = l; self.byCat[k] = grouped; self.recentAdded[k] = recent; self.topRated[k] = top
                        self.loading.remove(k)
                    }
                }
            }
        }
    }

    func reload() { Task { await loadAll() } }

    // MARK: المفضلة والتقدم
    func isFav(_ i: Item) -> Bool { favorites.contains { $0.key == i.key } }
    func toggleFav(_ i: Item) {
        if let idx = favorites.firstIndex(where: { $0.key == i.key }) { favorites.remove(at: idx) } else { favorites.insert(i, at: 0) }
        save("favorites", favorites)
    }

    func saveProgress(_ key: String, pos: Double, dur: Double, item: Item?) {
        guard pos > 5 else { return }
        progress[key] = Prog(pos: pos, dur: dur, updated: Date().timeIntervalSince1970)
        if progress.count > 400 {
            let keep = progress.sorted { $0.value.updated > $1.value.updated }.prefix(300)
            progress = Dictionary(uniqueKeysWithValues: keep.map { ($0.key, $0.value) })
        }
        save("progress", progress)
        if let it = item, it.kind != .live {
            recent.removeAll { $0.key == it.key }
            recent.insert(it, at: 0)
            if recent.count > 30 { recent.removeLast() }
            save("recent", recent)
        }
    }

    func fraction(_ key: String) -> Double { progress[key]?.fraction ?? 0 }

    // MARK: التشغيل
    func playMovie(_ it: Item) {
        guard let api = api else { return }
        let ext = it.ext.lowercased()
        var order: [String] = ["mp4", "m4v", "mov"].contains(ext) ? [ext, "m3u8"] : ["m3u8", ext]
        order = order.reduce(into: []) { if !$0.contains($1) { $0.append($1) } }
        let urls = order.compactMap { api.movieURL(it.id, $0) }
        playRequest = PlayRequest(title: it.name, urls: urls, key: it.key, item: it, start: resume(it.key), isLive: false)
    }

    func playEpisode(_ e: Episode, series: Item) {
        guard let api = api else { return }
        let ext = e.ext.lowercased()
        var order: [String] = ["mp4", "m4v", "mov"].contains(ext) ? [ext, "m3u8"] : ["m3u8", ext]
        order = order.reduce(into: []) { if !$0.contains($1) { $0.append($1) } }
        let urls = order.compactMap { api.episodeURL(e.id, $0) }
        playRequest = PlayRequest(title: series.name + " · " + e.title, urls: urls, key: e.key, item: series, start: resume(e.key), isLive: false)
    }

    func playLive(_ it: Item) {
        guard let api = api else { return }
        let urls = ["m3u8", "ts"].compactMap { api.liveURL(it.id, $0) }
        recentLive.removeAll { $0.key == it.key }; recentLive.insert(it, at: 0)
        if recentLive.count > 14 { recentLive.removeLast() }
        save("recentLive", recentLive)
        playRequest = PlayRequest(title: it.name, urls: urls, key: it.key, item: nil, start: 0, isLive: true)
    }

    private func resume(_ key: String) -> Double {
        guard let p = progress[key], p.fraction < 0.95 else { return 0 }
        return max(p.pos - 3, 0)
    }

    // MARK: البحث
    func search(_ q: String, kinds: [Kind] = [.movie, .series, .live]) -> [Item] {
        let needle = q.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).trimmingCharacters(in: .whitespaces)
        if needle.count < 2 { return [] }
        var out: [Item] = []
        for k in kinds {
            var n = 0
            for it in lists[k] ?? [] {
                if it.name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).contains(needle) {
                    out.append(it); n += 1
                    if n >= 80 { break }
                }
            }
        }
        return out
    }

    func addSearch(_ q: String) {
        let t = q.trimmingCharacters(in: .whitespaces)
        guard t.count >= 2 else { return }
        recentSearches.removeAll { $0 == t }; recentSearches.insert(t, at: 0)
        if recentSearches.count > 10 { recentSearches.removeLast() }
        save("recentSearches", recentSearches)
    }
    func clearSearches() { recentSearches = []; save("recentSearches", recentSearches) }

    /// بحث خارج الخيط الرئيسي حتى لا تتأخر الواجهة مع القوائم الكبيرة.
    func searchAsync(_ q: String, kinds: [Kind]) async -> [Item] {
        let needle = q.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).trimmingCharacters(in: .whitespaces)
        if needle.count < 2 { return [] }
        let snap: [(Kind, [Item])] = kinds.map { ($0, lists[$0] ?? []) }
        return await Task.detached(priority: .userInitiated) {
            var out: [Item] = []
            for (_, arr) in snap {
                var n = 0
                for it in arr {
                    if it.name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).contains(needle) {
                        out.append(it); n += 1
                        if n >= 120 { break }
                    }
                }
            }
            return out
        }.value
    }

    // MARK: الملفات الشخصية
    func reloadUserData() {
        favorites = load("favorites") ?? []; recent = load("recent") ?? []; recentLive = load("recentLive") ?? []
        progress = load("progress") ?? [:]; recentSearches = load("recentSearches") ?? []
    }
    func switchProfile(_ id: String) {
        guard profiles.contains(where: { $0.id == id }) else { return }
        activeID = id; ud.set(id, forKey: "activeProfile"); reloadUserData()
    }
    func saveProfiles() { save("profiles", profiles) }
    func addProfile(name: String, avatar: Int) -> Profile {
        let p = Profile(id: UUID().uuidString.prefix(8).lowercased().description, name: name, avatar: avatar)
        profiles.append(p); saveProfiles(); return p
    }
    func updateProfile(_ p: Profile) {
        if let i = profiles.firstIndex(where: { $0.id == p.id }) { profiles[i] = p; saveProfiles() }
    }
    func deleteProfile(_ id: String) {
        guard profiles.count > 1, id != "main" else { return }
        profiles.removeAll { $0.id == id }; saveProfiles()
        try? FileManager.default.removeItem(at: Profile.photoURL(id))
        for k in Store.userKeys { ud.removeObject(forKey: "\(id).\(k)") }
        if activeID == id { switchProfile(profiles[0].id) }
    }
}
