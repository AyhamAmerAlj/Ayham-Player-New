import SwiftUI
import AVKit

struct PlayerScreen: View {
    @EnvironmentObject var store: Store
    let req: PlayRequest
    @Environment(\.dismiss) var dismiss
    @State private var failed = false
    @State private var useVLC = false

    private var needsVLC: Bool {
        !req.isLive
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            Color.black.ignoresSafeArea()
            if !failed && (useVLC || needsVLC) {
                VLCPlayerView(req: req,
                              onProgress: { pos, dur in store.saveProgress(req.key, pos: pos, dur: dur, item: req.item) },
                              onFail: { failed = true },
                              onClose: { dismiss() })
                    .ignoresSafeArea()
            } else if !failed {
                PlayerHost(req: req,
                           onProgress: { pos, dur in if !req.isLive { store.saveProgress(req.key, pos: pos, dur: dur, item: req.item) } },
                           onFail: { useVLC = true })
                    .ignoresSafeArea()
            } else {
                ExternalOptions(req: req)
            }
            if failed || !(useVLC || needsVLC) {
                Button { dismiss() } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "chevron.down").font(.system(size: 14, weight: .heavy))
                        Text("رجوع").font(.system(size: 14, weight: .bold))
                    }.foregroundColor(.white).padding(.horizontal, 16).frame(height: 40).glassCapsule()
                }.padding(16)
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .statusBarHidden(true)
    }
}

struct ExternalOptions: View {
    let req: PlayRequest
    @Environment(\.openURL) var openURL
    @State private var copied = false

    private var link: String { (req.urls.last ?? req.urls.first)?.absoluteString ?? "" }
    private var enc: String { link.addingPercentEncoding(withAllowedCharacters: CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")) ?? link }

    var body: some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle.fill").font(.system(size: 40)).foregroundColor(Color(hex: 0xFFB347))
            Text("تعذّر تشغيل هذا المحتوى").font(.system(size: 18, weight: .bold)).foregroundColor(.white)
            Text("تأكد من الاتصال أو أن الاشتراك لا يستخدم أجهزة أخرى حاليًا").font(.system(size: 14)).foregroundColor(.dim).multilineTextAlignment(.center)
            Button { UIPasteboard.general.string = link; copied = true } label: {
                Text(copied ? "تم نسخ الرابط ✓" : "نسخ الرابط").font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
                    .frame(maxWidth: 300).padding(.vertical, 12).background(Color.white.opacity(0.15)).clipShape(Capsule())
            }
        }.padding(24)
    }

    private func optionButton(_ title: String, _ scheme: String) -> some View {
        Button { if let u = URL(string: scheme) { openURL(u) } } label: {
            Text(title).font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                .frame(maxWidth: 300).padding(.vertical, 12)
                .background(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing)).clipShape(Capsule())
        }
    }
}

struct PlayerHost: UIViewControllerRepresentable {
    let req: PlayRequest
    let onProgress: (Double, Double) -> Void
    let onFail: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let vc = AVPlayerViewController()
        vc.allowsPictureInPicturePlayback = true
        vc.entersFullScreenWhenPlaybackBegins = false
        context.coordinator.vc = vc
        context.coordinator.start(0)
        return vc
    }

    func updateUIViewController(_ vc: AVPlayerViewController, context: Context) {}

    static func dismantleUIViewController(_ vc: AVPlayerViewController, coordinator: Coordinator) { coordinator.teardown() }

    final class Coordinator {
        var parent: PlayerHost
        weak var vc: AVPlayerViewController?
        var player: AVPlayer?
        var timeObs: Any?
        var statusObs: NSKeyValueObservation?

        init(_ p: PlayerHost) { parent = p }

        func start(_ i: Int) {
            teardown()
            let all = parent.req.urls
            let urls = all.filter { $0.pathExtension == "m3u8" }.isEmpty ? all : all.filter { $0.pathExtension == "m3u8" }
            guard i < urls.count else { DispatchQueue.main.async { self.parent.onFail() }; return }
            let item = AVPlayerItem(url: urls[i])
            item.preferredForwardBufferDuration = parent.req.isLive ? 12 : 30
            let p = AVPlayer(playerItem: item)
            p.automaticallyWaitsToMinimizeStalling = true
            statusObs = item.observe(\.status, options: [.new]) { [weak self] it, _ in
                if it.status == .failed { DispatchQueue.main.async { self?.start(i + 1) } }
            }
            let startAt = parent.req.start
            if startAt > 5 { p.seek(to: CMTime(seconds: startAt, preferredTimescale: 600)) }
            timeObs = p.addPeriodicTimeObserver(forInterval: CMTime(seconds: 5, preferredTimescale: 1), queue: .main) { [weak self, weak p] t in
                let d = p?.currentItem?.duration.seconds ?? 0
                self?.parent.onProgress(t.seconds, d.isFinite ? d : 0)
            }
            vc?.player = p
            p.play()
            player = p
            // صوت بدون صورة (ترميز لا يدعمه المشغّل الأصلي مثل HEVC): حوّل للمشغّل الشامل
            DispatchQueue.main.asyncAfter(deadline: .now() + 7) { [weak self, weak item] in
                guard let self = self, let item = item, self.player?.currentItem === item else { return }
                if item.presentationSize == .zero { self.parent.onFail() }
            }
        }

        func teardown() {
            if let o = timeObs { player?.removeTimeObserver(o) }
            timeObs = nil
            statusObs?.invalidate(); statusObs = nil
            player?.pause()
            player = nil
        }
    }
}
