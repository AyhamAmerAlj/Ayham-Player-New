import SwiftUI
import UniformTypeIdentifiers
import MobileVLCKit

/// المشغّل الداخلي الشامل: يشغّل MKV وAVI وكل الترميزات (HEVC/AC3/DTS…) مع مسارات الصوت والترجمة.
final class VLCController: NSObject, ObservableObject, VLCMediaPlayerDelegate {
    let player = VLCMediaPlayer()
    @Published var playing = false
    @Published var buffering = true
    @Published var position: Double = 0     // 0...1
    @Published var elapsed = "0:00"
    @Published var total = "--:--"
    @Published var audioTracks: [(Int32, String)] = []
    @Published var subTracks: [(Int32, String)] = []
    @Published var curAudio: Int32 = -1
    @Published var curSub: Int32 = -1

    var urls: [URL] = []
    var idx = 0
    var start: Double = 0
    var isLive = false
    var onProgress: ((Double, Double) -> Void)?
    var onFail: (() -> Void)?
    private var lastSave = Date()
    private var started = false
    private var seeked = false

    func load(_ i: Int) {
        guard i < urls.count else { DispatchQueue.main.async { self.onFail?() }; return }
        idx = i; started = false; seeked = false
        player.stop()
        let m = VLCMedia(url: urls[i])
        m.addOptions(["network-caching": isLive ? 2500 : 1800, "file-caching": 1500, "http-user-agent": "AyhamPlayer/1.0", "http-reconnect": 1])
        player.media = m
        player.delegate = self
        player.play()
        DispatchQueue.main.asyncAfter(deadline: .now() + 20) { [weak self] in
            guard let s = self, s.idx == i, !s.started else { return }
            s.load(i + 1)
        }
    }

    func stop() { player.delegate = nil; player.stop() }
    func toggle() { player.isPlaying ? player.pause() : player.play() }
    func skip(_ s: Int32) { s > 0 ? player.jumpForward(s) : player.jumpBackward(-s) }
    func seek(_ f: Double) { player.position = Float(max(0, min(1, f))) }
    func setAudio(_ i: Int32) { player.currentAudioTrackIndex = i; curAudio = i }
    func setSub(_ i: Int32) { player.currentVideoSubTitleIndex = i; curSub = i }
    @Published var subDelay: Double = 0   // ثوانٍ
    func addSubtitle(_ url: URL) {
        player.addPlaybackSlave(url, type: .subtitle, enforce: true)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) { self.refreshTracks() }
    }
    func nudgeDelay(_ d: Double) {
        subDelay = d == 0 ? 0 : subDelay + d
        player.currentVideoSubTitleDelay = Int(subDelay * 1_000_000)
    }

    private func fmt(_ ms: Int32) -> String {
        let t = Int(max(0, ms) / 1000)
        return t >= 3600 ? String(format: "%d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60) : String(format: "%d:%02d", t / 60, t % 60)
    }

    func refreshTracks() {
        let an = (player.audioTrackNames as? [String]) ?? [], ai = (player.audioTrackIndexes as? [NSNumber]) ?? []
        audioTracks = zip(ai, an).map { ($0.int32Value, $1) }
        let sn = (player.videoSubTitlesNames as? [String]) ?? [], si = (player.videoSubTitlesIndexes as? [NSNumber]) ?? []
        subTracks = zip(si, sn).map { ($0.int32Value, $1) }
        curAudio = player.currentAudioTrackIndex; curSub = player.currentVideoSubTitleIndex
    }

    func mediaPlayerStateChanged(_ n: Notification) {
        switch player.state {
        case .playing:
            playing = true; buffering = false
            if !started { started = true; refreshTracks() }
        case .paused: playing = false
        case .buffering: buffering = !player.isPlaying
        case .error:
            DispatchQueue.main.async { self.load(self.idx + 1) }
        case .ended: playing = false
        default: break
        }
    }

    func mediaPlayerTimeChanged(_ n: Notification) {
        let cur = player.time.intValue
        let len = player.media?.length.intValue ?? 0
        elapsed = fmt(cur)
        if len > 0 { total = fmt(len); position = Double(cur) / Double(len) }
        if !seeked, start > 5, len > 0, started {
            seeked = true
            player.time = VLCTime(int: Int32(start * 1000))
        }
        if started && Date().timeIntervalSince(lastSave) > 5 {
            lastSave = Date()
            if len > 0 { onProgress?(Double(cur) / 1000, Double(len) / 1000) }
        }
        if audioTracks.isEmpty && started { refreshTracks() }
    }
}

struct VLCSurface: UIViewRepresentable {
    let controller: VLCController
    func makeUIView(context: Context) -> UIView {
        let v = UIView(); v.backgroundColor = .black
        controller.player.drawable = v
        return v
    }
    func updateUIView(_ uiView: UIView, context: Context) {}
}

struct VLCPlayerView: View {
    let req: PlayRequest
    let onProgress: (Double, Double) -> Void
    let onFail: () -> Void
    @StateObject private var c = VLCController()
    @State private var show = true
    @State private var dragging = false
    @State private var dragPos = 0.0
    @State private var hideTask: DispatchWorkItem?
    @State private var importing = false
    @State private var askURL = false
    @State private var subURL = ""
    @State private var note: String?

    var body: some View {
        ZStack {
            VLCSurface(controller: c).ignoresSafeArea()
            Color.clear.contentShape(Rectangle()).onTapGesture { toggleControls() }
            if c.buffering { ProgressView().scaleEffect(1.6).tint(.white) }
            if show { controls.transition(.opacity) }
            if let n = note { Text(n).font(.system(size: 14, weight: .semibold)).foregroundColor(.white).padding(.horizontal, 16).padding(.vertical, 10).glassCapsule(interactive: false).frame(maxHeight: .infinity, alignment: .top).padding(.top, 70) }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.data, .text, .plainText]) { res in
            guard case .success(let u) = res else { return }
            let ok = u.startAccessingSecurityScopedResource(); defer { if ok { u.stopAccessingSecurityScopedResource() } }
            let dst = FileManager.default.temporaryDirectory.appendingPathComponent(u.lastPathComponent)
            try? FileManager.default.removeItem(at: dst)
            if (try? FileManager.default.copyItem(at: u, to: dst)) != nil { c.addSubtitle(dst); flash("تمت إضافة الترجمة") } else { flash("تعذّر قراءة الملف") }
        }
        .alert("ترجمة من رابط", isPresented: $askURL) {
            TextField("https://…/sub.srt", text: $subURL).textInputAutocapitalization(.never).autocorrectionDisabled()
            Button("إضافة") { downloadSub() }
            Button("إلغاء", role: .cancel) {}
        }
        .onAppear {
            // للأفلام: الصيغة الأصلية أولًا (mkv…) ثم m3u8
            c.urls = req.isLive ? req.urls : (req.urls.filter { $0.pathExtension != "m3u8" } + req.urls.filter { $0.pathExtension == "m3u8" })
            c.start = req.start; c.isLive = req.isLive
            c.onProgress = onProgress; c.onFail = onFail
            c.load(0); scheduleHide()
        }
        .onDisappear { c.stop() }
    }

    private var controls: some View {
        VStack {
            HStack {
                Spacer()
                Text(req.title).font(.system(size: 14, weight: .semibold)).foregroundColor(.white).lineLimit(1).padding(.trailing, 60)
                tracksMenu
            }.padding(.top, 14).padding(.horizontal, 16)
            Spacer()
            HStack(spacing: 44) {
                if !req.isLive { roundBtn("gobackward.10") { c.skip(-10); scheduleHide() } }
                roundBtn(c.playing ? "pause.fill" : "play.fill", big: true) { c.toggle(); scheduleHide() }
                if !req.isLive { roundBtn("goforward.10") { c.skip(10); scheduleHide() } }
            }
            Spacer()
            if !req.isLive {
                VStack(spacing: 4) {
                    Slider(value: Binding(get: { dragging ? dragPos : c.position }, set: { dragPos = $0 }), in: 0...1) { e in
                        dragging = e
                        if !e { c.seek(dragPos); scheduleHide() }
                    }.tint(.accent2)
                    HStack { Text(c.elapsed); Spacer(); Text(c.total) }.font(.system(size: 12, weight: .medium).monospacedDigit()).foregroundColor(.white.opacity(0.85))
                }.padding(.horizontal, 20).padding(.bottom, 24)
            } else {
                Text("● مباشر").font(.system(size: 13, weight: .bold)).foregroundColor(.red).padding(.bottom, 24)
            }
        }
        .background(LinearGradient(colors: [.black.opacity(0.6), .clear, .black.opacity(0.7)], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .environment(\.layoutDirection, .leftToRight)
    }

    private var tracksMenu: some View {
        Menu {
            if !c.audioTracks.isEmpty {
                Section("الصوت") {
                    ForEach(c.audioTracks, id: \.0) { t in
                        Button { c.setAudio(t.0) } label: { Label(t.1, systemImage: c.curAudio == t.0 ? "checkmark" : "waveform") }
                    }
                }
            }
            if !c.subTracks.isEmpty {
                Section("الترجمة") {
                    ForEach(c.subTracks, id: \.0) { t in
                        Button { c.setSub(t.0) } label: { Label(t.1, systemImage: c.curSub == t.0 ? "checkmark" : "captions.bubble") }
                    }
                }
            }
            Section("ملف ترجمة") {
                Button { importing = true } label: { Label("استيراد ملف (SRT / VTT / ASS)", systemImage: "doc.badge.plus") }
                Button { subURL = ""; askURL = true } label: { Label("ترجمة من رابط", systemImage: "link") }
                Button { c.nudgeDelay(0.5); flash(String(format: "تأخير الترجمة %+.1f ث", c.subDelay)) } label: { Label("تأخير الترجمة +0.5ث", systemImage: "goforward") }
                Button { c.nudgeDelay(-0.5); flash(String(format: "تأخير الترجمة %+.1f ث", c.subDelay)) } label: { Label("تقديم الترجمة −0.5ث", systemImage: "gobackward") }
                Button { c.nudgeDelay(0); flash("تم تصفير التزامن") } label: { Label("تصفير التزامن", systemImage: "arrow.counterclockwise") }
            }
        } label: {
            Image(systemName: "captions.bubble.fill").font(.system(size: 18)).foregroundColor(.white)
                .frame(width: 38, height: 38).glassCircle()
        }
    }

    private func roundBtn(_ icon: String, big: Bool = false, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            Image(systemName: icon).font(.system(size: big ? 34 : 26)).foregroundColor(.white)
                .frame(width: big ? 78 : 56, height: big ? 78 : 56).glassCircle()
        }
    }

    private func flash(_ t: String) {
        withAnimation { note = t }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) { withAnimation { note = nil } }
    }
    private func downloadSub() {
        guard let u = URL(string: subURL.trimmingCharacters(in: .whitespaces)) else { flash("رابط غير صالح"); return }
        URLSession.shared.downloadTask(with: u) { tmp, resp, _ in
            DispatchQueue.main.async {
                guard let tmp = tmp else { flash("تعذّر تنزيل الترجمة"); return }
                var name = u.lastPathComponent; if !name.contains(".") { name += ".srt" }
                let dst = FileManager.default.temporaryDirectory.appendingPathComponent(name)
                try? FileManager.default.removeItem(at: dst)
                if (try? FileManager.default.moveItem(at: tmp, to: dst)) != nil { c.addSubtitle(dst); flash("تمت إضافة الترجمة") } else { flash("تعذّر حفظ الترجمة") }
            }
        }.resume()
    }

    private func toggleControls() { withAnimation(.easeInOut(duration: 0.2)) { show.toggle() }; if show { scheduleHide() } }
    private func scheduleHide() {
        hideTask?.cancel()
        let w = DispatchWorkItem { withAnimation(.easeInOut(duration: 0.25)) { show = false } }
        hideTask = w
        DispatchQueue.main.asyncAfter(deadline: .now() + 4, execute: w)
    }
}
