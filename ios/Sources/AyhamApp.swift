import SwiftUI
import AVFoundation

@main
struct AyhamApp: App {
    @StateObject private var store = Store()
    @StateObject private var updater = Updater()

    init() {
        URLCache.shared = URLCache(memoryCapacity: 60 * 1024 * 1024, diskCapacity: 400 * 1024 * 1024)
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        try? AVAudioSession.sharedInstance().setActive(true)
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .environmentObject(updater)
                .task { await updater.check(silent: true) }
                .alert("تحديث جديد متوفر", isPresented: $updater.showAlert) {
                    Button("تنزيل التحديث") { if let u = updater.url { UIApplication.shared.open(u) } }
                    Button("لاحقًا", role: .cancel) {}
                } message: { Text("نسخة \(updater.latest) متوفرة (نسختك \(Updater.current)). نزّل الملف ثم ثبّته بأداة التوقيع فوق القديم بدون حذف.") }
                .environment(\.layoutDirection, .rightToLeft)
                .preferredColorScheme(.dark)
                .tint(.accent)
        }
    }
}

struct RootView: View {
    @EnvironmentObject var store: Store

    @State private var splash = true

    var body: some View {
        ZStack {
            Group {
                if store.account == nil { LoginView() } else { MainTabs() }
            }
            if splash {
                SplashView { withAnimation(.easeInOut(duration: 0.55)) { splash = false } }
                    .transition(.opacity).zIndex(10)
            }
        }
        .fullScreenCover(item: $store.playRequest) { req in
            PlayerScreen(req: req).environmentObject(store)
        }
    }
}

struct MainTabs: View {
    var body: some View {
        TabView {
            NavigationStack { HomeView() }.tabItem { Label("الرئيسية", systemImage: "house.fill") }
            NavigationStack { BrowseView(kind: .movie) }.tabItem { Label("أفلام", systemImage: "film.fill") }
            NavigationStack { BrowseView(kind: .series) }.tabItem { Label("مسلسلات", systemImage: "play.rectangle.on.rectangle.fill") }
            NavigationStack { LiveView() }.tabItem { Label("مباشر", systemImage: "dot.radiowaves.left.and.right") }
            NavigationStack { SearchTab() }.tabItem { Label("بحث", systemImage: "magnifyingglass") }
        }
    }
}
