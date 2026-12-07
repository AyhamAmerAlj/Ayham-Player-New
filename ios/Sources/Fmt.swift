import Foundation

enum Fmt {
    /// 4980 ثانية → "1س 23د"
    static func hm(_ sec: Double) -> String {
        let m = max(0, Int((sec / 60).rounded()))
        let h = m / 60
        return h > 0 ? "\(h)س \(m % 60)د" : "\(m)د"
    }
    /// وقت الساعة بأرقام لاتينية و ص/م
    static func clock(_ d: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "h:mm a"
        f.amSymbol = "ص"; f.pmSymbol = "م"
        return f.string(from: d)
    }
    static func endsAt(remaining sec: Double, rate: Double = 1) -> String {
        clock(Date().addingTimeInterval(sec / max(rate, 0.1)))
    }
    /// "01:45:30" أو "105 min" أو "105" → دقائق
    static func minutes(_ s: String) -> Int? {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.contains(":") {
            let p = t.split(separator: ":").compactMap { Int($0) }
            if p.count == 3 { return p[0] * 60 + p[1] + (p[2] >= 30 ? 1 : 0) }
            if p.count == 2 { return p[0] * 60 + p[1] }
            return nil
        }
        let digits = t.filter { $0.isNumber }
        guard let n = Int(digits), n > 0 else { return nil }
        return n > 600 ? n / 60 : n
    }
}
