import Foundation

enum Kind: String, Codable, CaseIterable {
    case live, movie, series
    var title: String {
        switch self {
        case .live: return "مباشر"
        case .movie: return "أفلام"
        case .series: return "مسلسلات"
        }
    }
}

struct Account: Codable, Equatable {
    var server: String
    var user: String
    var pass: String
}

struct AccountInfo: Codable, Equatable {
    var status: String
    var expires: String
    var maxConnections: String
}

struct Category: Identifiable, Hashable {
    let id: String
    let name: String
}

struct Item: Identifiable, Codable, Hashable {
    var kind: Kind
    var id: String
    var name: String
    var image: String
    var cat: String
    var rating: Double
    var ext: String
    var added: Int
    var key: String { kind.rawValue + ":" + id }
}

struct Details {
    var plot = ""
    var cast = ""
    var genre = ""
    var year = ""
    var duration = ""
    var rating = ""
    var backdrop = ""
    var trailer = ""
}

struct Episode: Identifiable, Hashable {
    var id: String
    var season: Int
    var num: Int
    var title: String
    var ext: String
    var image: String
    var plot: String
    var duration: String
    var key: String { "ep:" + id }
}

struct SeriesInfo {
    var details = Details()
    var seasons: [Int: [Episode]] = [:]
}

struct Prog: Codable {
    var pos: Double
    var dur: Double
    var updated: Double
    var fraction: Double { dur > 0 ? min(max(pos / dur, 0), 1) : 0 }
}

struct PlayRequest: Identifiable {
    let id = UUID()
    var title: String
    var urls: [URL]
    var key: String
    var item: Item?
    var start: Double
    var isLive: Bool
}
