import SwiftUI

/// يتحقق من وجود نسخة IPA أحدث على GitHub. iOS لا يسمح بتثبيت تطبيق من داخل نفسه،
/// فيفتح الرابط للتنزيل ثم تثبّته بأداة التوقيع كتحديث فوق القديم (بدون حذف).
@MainActor
final class Updater: ObservableObject {
    @Published var latest: Int = 0
    @Published var url: URL?
    @Published var checking = false
    @Published var showAlert = false
    @Published var message: String?

    static var current: Int { Int(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "") ?? 0 }
    var hasUpdate: Bool { latest > Updater.current && url != nil }

    func check(silent: Bool) async {
        checking = true; defer { checking = false }
        guard let u = URL(string: "https://api.github.com/repos/AyhamAmerAlj/Ayham-Player-New/releases?per_page=30") else { return }
        var r = URLRequest(url: u); r.timeoutInterval = 20
        r.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        r.setValue("AyhamPlayer", forHTTPHeaderField: "User-Agent")
        guard let (d, _) = try? await URLSession.shared.data(for: r),
              let arr = try? JSONSerialization.jsonObject(with: d) as? [[String: Any]] else {
            if !silent { message = "تعذّر التحقق من التحديث. تأكد من الإنترنت." }
            return
        }
        var best = 0; var bestURL: URL?
        for rel in arr {
            guard let tag = rel["tag_name"] as? String, tag.hasPrefix("ios-build-"), let n = Int(tag.dropFirst(10)), n > best,
                  let assets = rel["assets"] as? [[String: Any]],
                  let a = assets.first(where: { ($0["name"] as? String)?.hasSuffix(".ipa") == true }),
                  let s = a["browser_download_url"] as? String, let link = URL(string: s) else { continue }
            best = n; bestURL = link
        }
        latest = best; url = bestURL
        if hasUpdate { message = nil; showAlert = true }
        else if !silent { message = "أنت على آخر نسخة (\(Updater.current))." }
    }
}
