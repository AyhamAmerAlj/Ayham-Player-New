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
    @State private var gate = true
    @AppStorage("theme") private var themeID = "original"
    @AppStorage("snow") private var snowOn = true

    var body: some View {
        let _ = Themes.apply(themeID)
        ZStack {
            Group {
                if store.account == nil { LoginView() }
                else if gate && store.profiles.count > 1 { ProfileGate { withAnimation { gate = false } } }
                else { MainTabs() }
            }.id(themeID)
            if snowOn && XmasSeason.active { SnowOverlay().zIndex(5) }
            if splash {
                SplashView { withAnimation(.easeInOut(duration: 0.55)) { splash = false } }
                    .transition(.opacity).zIndex(10)
            }
        }
        .onAppear { XmasSeason.sync(themeID: &themeID) }
        .task { try? await Task.sleep(nanoseconds: 1_500_000_000); XmasSeason.syncIcon() }
        .fullScreenCover(item: $store.playRequest) { req in
            PlayerScreen(req: req).environmentObject(store)
        }
    }
}

struct MainTabs: View {
    @State private var tab = 0
    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { HomeView() }.tag(0).tabItem { Label("الرئيسية", systemImage: "house.fill") }
            NavigationStack { BrowseView(kind: .movie) }.tag(1).tabItem { Label("أفلام", systemImage: "film.fill") }
            NavigationStack { BrowseView(kind: .series) }.tag(2).tabItem { Label("مسلسلات", systemImage: "play.rectangle.on.rectangle.fill") }
            NavigationStack { LiveView() }.tag(3).tabItem { Label("مباشر", systemImage: "dot.radiowaves.left.and.right") }
            NavigationStack { SearchTab() }.tag(4).tabItem { Label("بحث", systemImage: "magnifyingglass") }
        }
        .onChange(of: tab) { _ in Sound.shared.move() }
        .overlay(alignment: .bottom) {
            if XmasSeason.active { XmasBanner().padding(.bottom, 52).allowsHitTesting(false) }
        }
    }
}
