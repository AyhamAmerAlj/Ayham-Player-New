import Foundation

enum APIError: LocalizedError {
    case bad, http(Int), unexpected, wrongCreds
    var errorDescription: String? {
        switch self {
        case .bad: return "عنوان السيرفر غير صحيح"
        case .http(let c): return "السيرفر رفض الاتصال (HTTP \(c))"
        case .unexpected: return "رد غير متوقع من السيرفر"
        case .wrongCreds: return "اسم المستخدم أو كلمة المرور غير صحيحة"
        }
    }
}

private let unreserved = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")

func pct(_ s: String) -> String { s.addingPercentEncoding(withAllowedCharacters: unreserved) ?? s }

func str(_ d: [String: Any], _ k: String) -> String {
    guard let v = d[k] else { return "" }
    if v is NSNull { return "" }
    if let s = v as? String { return s }
    if let n = v as? NSNumber { return n.stringValue }
    if let a = v as? [Any], let f = a.first {
        if let s = f as? String { return s }
        if let n = f as? NSNumber { return n.stringValue }
    }
    return ""
}

struct XtreamAPI {
    let acc: Account

    static func normalize(_ raw: String) -> String {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return s }
        if !s.lowercased().hasPrefix("http://") && !s.lowercased().hasPrefix("https://") { s = "http://" + s }
        while s.hasSuffix("/") { s.removeLast() }
        if let r = s.range(of: "/player_api.php") { s = String(s[..<r.lowerBound]) }
        if let r = s.range(of: "/get.php") { s = String(s[..<r.lowerBound]) }
        return s
    }

    private func makeURL(_ action: String?, _ params: [String: String]) -> URL? {
        var q = "username=\(pct(acc.user))&password=\(pct(acc.pass))"
        if let a = action { q += "&action=\(pct(a))" }
        for (k, v) in params { q += "&\(pct(k))=\(pct(v))" }
        return URL(string: acc.server + "/player_api.php?" + q)
    }

    private func fetch(_ action: String?, _ params: [String: String] = [:]) async throws -> Any {
        guard let u = makeURL(action, params) else { throw APIError.bad }
        let cfg = URLSessionConfiguration.ephemeral
        cfg.httpAdditionalHeaders = ["Accept": "*/*", "Accept-Encoding": "gzip"]
        let session = URLSession(configuration: cfg)
        let agents = ["AyhamPlayer/1.0", "okhttp/4.12.0", "VLC/3.0.20 LibVLC/3.0.20", "Lavf/60.3.100"]
        var d = Data(); var last = 0
        for (i, ua) in agents.enumerated() {
            var r = URLRequest(url: u)
            r.setValue(ua, forHTTPHeaderField: "User-Agent")
            r.timeoutInterval = 90
            let (data, resp) = try await session.data(for: r)
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 200
            if code == 401 || code == 403 { throw APIError.wrongCreds }
            if code >= 400 {
                last = code
                if i < agents.count - 1 { try? await Task.sleep(nanoseconds: 700_000_000); continue }
                throw APIError.http(code)
            }
            d = data; last = 0; break
        }
        if last != 0 { throw APIError.http(last) }
        return try JSONSerialization.jsonObject(with: d, options: [.fragmentsAllowed])
    }

    func login() async throws -> AccountInfo {
        guard let root = try await fetch(nil) as? [String: Any], let ui = root["user_info"] as? [String: Any] else { throw APIError.unexpected }
        if str(ui, "auth") == "0" { throw APIError.wrongCreds }
        var exp = ""
        if let t = TimeInterval(str(ui, "exp_date")) {
            let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; f.locale = Locale(identifier: "en_US_POSIX")
            exp = f.string(from: Date(timeIntervalSince1970: t))
        }
        return AccountInfo(status: str(ui, "status"), expires: exp, maxConnections: str(ui, "max_connections"))
    }

    func categories(_ kind: Kind) async throws -> [Category] {
        let action: String
        switch kind {
        case .live: action = "get_live_categories"
        case .movie: action = "get_vod_categories"
        case .series: action = "get_series_categories"
        }
        guard let arr = try await fetch(action) as? [[String: Any]] else { return [] }
        var seen = Set<String>()
        return arr.compactMap { d in
            let id = str(d, "category_id")
            if id.isEmpty || seen.contains(id) { return nil }
            seen.insert(id)
            return Category(id: id, name: str(d, "category_name"))
        }
    }

    func list(_ kind: Kind) async throws -> [Item] {
        let action: String
        switch kind {
        case .live: action = "get_live_streams"
        case .movie: action = "get_vod_streams"
        case .series: action = "get_series"
        }
        guard let arr = try await fetch(action) as? [[String: Any]] else { return [] }
        return arr.compactMap { d in
            let id = kind == .series ? str(d, "series_id") : str(d, "stream_id")
            if id.isEmpty { return nil }
            let img = kind == .series ? str(d, "cover") : str(d, "stream_icon")
            let added = Int(kind == .series ? str(d, "last_modified") : str(d, "added")) ?? 0
            return Item(
                kind: kind, id: id, name: str(d, "name"), image: img, cat: str(d, "category_id"),
                rating: Double(str(d, "rating")) ?? 0,
                ext: kind == .movie ? (str(d, "container_extension").isEmpty ? "mp4" : str(d, "container_extension")) : "",
                added: added
            )
        }
    }

    func movieDetails(_ id: String) async throws -> Details {
        guard let root = try await fetch("get_vod_info", ["vod_id": id]) as? [String: Any], let i = root["info"] as? [String: Any] else { return Details() }
        var d = Details()
        d.plot = str(i, "plot").isEmpty ? str(i, "description") : str(i, "plot")
        d.cast = str(i, "cast").isEmpty ? str(i, "actors") : str(i, "cast")
        d.genre = str(i, "genre")
        let rd = str(i, "releasedate").isEmpty ? str(i, "releaseDate") : str(i, "releasedate")
        d.year = String(rd.prefix(4))
        d.duration = str(i, "duration")
        d.rating = str(i, "rating")
        d.backdrop = str(i, "backdrop_path")
        d.trailer = str(i, "youtube_trailer")
        return d
    }

    func seriesInfo(_ id: String) async throws -> SeriesInfo {
        guard let root = try await fetch("get_series_info", ["series_id": id]) as? [String: Any] else { return SeriesInfo() }
        var out = SeriesInfo()
        if let i = root["info"] as? [String: Any] {
            var d = Details()
            d.plot = str(i, "plot"); d.cast = str(i, "cast"); d.genre = str(i, "genre")
            let rd = str(i, "releaseDate").isEmpty ? str(i, "release_date") : str(i, "releaseDate")
            d.year = String(rd.prefix(4)); d.duration = str(i, "episode_run_time"); d.rating = str(i, "rating")
            d.backdrop = str(i, "backdrop_path"); d.trailer = str(i, "youtube_trailer")
            out.details = d
        }
        func parse(_ e: Any, _ fallback: Int) -> Episode? {
            guard let o = e as? [String: Any] else { return nil }
            let inf = o["info"] as? [String: Any]
            let n = Int(str(o, "episode_num")) ?? 0
            return Episode(
                id: str(o, "id"), season: Int(str(o, "season")) ?? fallback, num: n,
                title: str(o, "title").isEmpty ? "حلقة \(n)" : str(o, "title"),
                ext: str(o, "container_extension").isEmpty ? "mp4" : str(o, "container_extension"),
                image: inf.map { str($0, "movie_image") } ?? "", plot: inf.map { str($0, "plot") } ?? "",
                duration: inf.map { str($0, "duration") } ?? ""
            )
        }
        if let m = root["episodes"] as? [String: Any] {
            for (k, v) in m {
                guard let s = Int(k), let arr = v as? [Any] else { continue }
                out.seasons[s] = arr.compactMap { parse($0, s) }.sorted { $0.num < $1.num }
            }
        } else if let a = root["episodes"] as? [Any] {
            var i = 1
            for sea in a {
                if let arr = sea as? [Any] { out.seasons[i] = arr.compactMap { parse($0, i) }.sorted { $0.num < $1.num }; i += 1 }
            }
        }
        return out
    }

    // روابط التشغيل
    func liveURL(_ id: String, _ fmt: String) -> URL? { URL(string: "\(acc.server)/live/\(pct(acc.user))/\(pct(acc.pass))/\(id).\(fmt)") }
    func movieURL(_ id: String, _ ext: String) -> URL? { URL(string: "\(acc.server)/movie/\(pct(acc.user))/\(pct(acc.pass))/\(id).\(ext)") }
    func episodeURL(_ id: String, _ ext: String) -> URL? { URL(string: "\(acc.server)/series/\(pct(acc.user))/\(pct(acc.pass))/\(id).\(ext)") }
}
