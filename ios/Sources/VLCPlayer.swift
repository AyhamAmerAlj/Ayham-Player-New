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
    @Published var lengthMs: Int32 = 0
    @Published var rate: Float = 1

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
    func seekMs(_ ms: Int32) { player.time = VLCTime(int: max(0, ms)) }
    func nudgeDelay(_ d: Double) {
        subDelay = d == 0 ? 0 : subDelay + d
        player.currentVideoSubTitleDelay = Int(subDelay * 1_000_000)
    }

    func setRate(_ r: Float) { player.rate = r; rate = r }
    func fmt(_ ms: Int32) -> String {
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
            if !started {
                started = true; refreshTracks()
                let i = idx
                DispatchQueue.main.asyncAfter(deadline: .now() + 9) { [weak self] in
                    guard let s = self, s.idx == i else { return }
                    if !s.player.hasVideoOut && i + 1 < s.urls.count { s.load(i + 1) }   // صوت بلا صورة: جرّب الرابط التالي
                }
            }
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
        if len > 0 { total = fmt(len); position = Double(cur) / Double(len); lengthMs = len }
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

struct Scrubber: View {
    let value: Double
    var colors: [Color] = [.accent, .accent2]
    let label: (Double) -> String
    let onCommit: (Double) -> Void
    let onDragChange: (Bool) -> Void
    @State private var dragging = false
    @State private var drag = 0.0

    var body: some View {
        GeometryReader { g in
            let w = max(g.size.width, 1)
            let p = min(max(dragging ? drag : value, 0), 1)
            let h: CGFloat = dragging ? 9 : 5
            let r: CGFloat = dragging ? 12 : 6
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.22)).frame(height: h)
                Capsule().fill(LinearGradient(colors: colors, startPoint: .leading, endPoint: .trailing)).frame(width: w * p, height: h)
                Circle().fill(Color.white).frame(width: r * 2, height: r * 2)
                    .shadow(color: (colors.first ?? .accent2).opacity(0.85), radius: dragging ? 10 : 4)
                    .offset(x: w * p - r)
                if dragging {
                    Text(label(p)).font(.system(size: 14, weight: .bold).monospacedDigit()).foregroundColor(.white)
                        .padding(.horizontal, 12).padding(.vertical, 6).glassCapsule(interactive: false)
                        .offset(x: min(max(w * p - 34, 0), w - 80), y: -44)
                }
            }
            .frame(maxHeight: .infinity, alignment: .center)
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { v in
                    if !dragging { dragging = true; onDragChange(true); UIImpactFeedbackGenerator(style: .light).impactOccurred() }
                    drag = min(max(v.location.x / w, 0), 1)
                }
                .onEnded { v in
                    onCommit(min(max(v.location.x / w, 0), 1))
                    withAnimation(.easeOut(duration: 0.15)) { dragging = false }
                    onDragChange(false)
                })
            .animation(.spring(response: 0.25, dampingFraction: 0.75), value: dragging)
        }.frame(height: 34)
    }
}

struct VLCPlayerView: View {
    let req: PlayRequest
    let onProgress: (Double, Double) -> Void
    let onFail: () -> Void
    let onClose: () -> Void
    @StateObject private var c = VLCController()
    @StateObject private var palette = PosterPalette()
    @State private var show = true
    @State private var scrubbing = false
    @State private var hideTask: DispatchWorkItem?
    @State private var importing = false
    @State private var askURL = false
    @State private var subURL = ""
    @State private var note: String?

    var body: some View {
        ZStack {
            VLCSurface(controller: c).ignoresSafeArea()
            HStack(spacing: 0) {
                Color.clear.contentShape(Rectangle()).onTapGesture(count: 2) { if !req.isLive { c.skip(-10); flash("−10 ث") } }
                Color.clear.contentShape(Rectangle()).onTapGesture(count: 2) { if !req.isLive { c.skip(10); flash("+10 ث") } }
            }
            Color.clear.contentShape(Rectangle()).onTapGesture { toggleControls() }.allowsHitTesting(!show || true)
            if c.buffering { ProgressView().scaleEffect(1.7).tint(.white) }
            if show { controls.transition(.opacity) }
            if let n = note {
                Text(n).font(.system(size: 14, weight: .semibold)).foregroundColor(.white).padding(.horizontal, 16).padding(.vertical, 10)
                    .glassCapsule(interactive: false).frame(maxHeight: .infinity, alignment: .top).padding(.top, 76)
            }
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
            c.urls = req.isLive ? req.urls.sorted { $0.pathExtension == "ts" && $1.pathExtension != "ts" } : (req.urls.filter { $0.pathExtension != "m3u8" } + req.urls.filter { $0.pathExtension == "m3u8" })
            c.start = req.start; c.isLive = req.isLive
            c.onProgress = onProgress; c.onFail = onFail
            c.load(0); scheduleHide()
        }
        .task { if let img = req.item?.image, !img.isEmpty { await palette.load(img) } }
        .onDisappear { c.stop() }
    }

    // MARK: الواجهة
    private var controls: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button { onClose() } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "chevron.down").font(.system(size: 14, weight: .heavy))
                        Text("رجوع").font(.system(size: 14, weight: .bold))
                    }.foregroundColor(.white).padding(.horizontal, 16).frame(height: 40).glassCapsule()
                }
                Spacer(minLength: 8)
                Text(req.title).font(.system(size: 15, weight: .heavy)).foregroundColor(.white).lineLimit(1).shadow(color: .black.opacity(0.7), radius: 6)
                Spacer(minLength: 8)
                if !req.isLive { speedMenu }
                tracksMenu
            }.padding(.top, 14).padding(.horizontal, 18)

            Spacer()
            HStack(spacing: 56) {
                if !req.isLive { skipBtn("gobackward.10", -10) }
                Button { c.toggle(); scheduleHide() } label: {
                    Image(systemName: c.playing ? "pause.fill" : "play.fill").font(.system(size: 36)).foregroundColor(.white)
                        .frame(width: 88, height: 88).glassCircle()
                }.buttonStyle(PressStyle())
                if !req.isLive { skipBtn("goforward.10", 10) }
            }
            Spacer()

            if !req.isLive {
                VStack(spacing: 6) {
                    if c.lengthMs > 0 {
                        HStack(spacing: 6) {
                            Image(systemName: "clock").font(.system(size: 11, weight: .bold))
                            Text("متبقي \(Fmt.hm(remainingSec)) · ينتهي \(Fmt.endsAt(remaining: remainingSec, rate: Double(c.rate)))").font(.system(size: 13, weight: .bold))
                        }.foregroundColor(.white).padding(.horizontal, 14).padding(.vertical, 7).glassCapsule(interactive: false)
                    }
                    Scrubber(value: c.position, colors: [palette.main, palette.light],
                             label: { p in c.fmt(Int32(p * Double(c.lengthMs))) },
                             onCommit: { p in c.seek(p); scheduleHide() },
                             onDragChange: { d in scrubbing = d; if d { hideTask?.cancel() } })
                    HStack {
                        Text(c.elapsed)
                        Spacer()
                        Text("−" + remaining)
                    }.font(.system(size: 13, weight: .semibold).monospacedDigit()).foregroundColor(.white.opacity(0.85))
                }.padding(.horizontal, 24).padding(.bottom, 22)
            } else {
                Label("مباشر", systemImage: "circle.fill").font(.system(size: 13, weight: .bold)).foregroundColor(.white)
                    .padding(.horizontal, 14).padding(.vertical, 7).glassCapsule(interactive: false).padding(.bottom, 24)
            }
        }
        .background(LinearGradient(stops: [.init(color: .black.opacity(0.65), location: 0), .init(color: .clear, location: 0.3), .init(color: .clear, location: 0.6), .init(color: .black.opacity(0.75), location: 1)], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .environment(\.layoutDirection, .leftToRight)
    }

    private var remainingSec: Double { c.lengthMs > 0 ? Double(c.lengthMs) / 1000 * (1 - c.position) : 0 }

    private var remaining: String {
        guard c.lengthMs > 0 else { return c.total }
        return c.fmt(max(0, c.lengthMs - Int32(c.position * Double(c.lengthMs))))
    }

    private func skipBtn(_ icon: String, _ s: Int32) -> some View {
        Button { c.skip(s); scheduleHide() } label: {
            Image(systemName: icon).font(.system(size: 34, weight: .regular)).foregroundColor(.white)
                .frame(width: 64, height: 64).shadow(color: .black.opacity(0.6), radius: 8)
        }.buttonStyle(PressStyle())
    }

    private var speedMenu: some View {
        Menu {
            ForEach([Float(0.75), 1, 1.25, 1.5, 2], id: \.self) { r in
                Button { c.setRate(r); flash("السرعة \(r == 1 ? "عادية" : String(format: "%gx", r))") } label: { Label(String(format: "%gx", r), systemImage: c.rate == r ? "checkmark" : "speedometer") }
            }
        } label: {
            Text(c.rate == 1 ? "1x" : String(format: "%gx", c.rate)).font(.system(size: 13, weight: .heavy)).foregroundColor(.white)
                .frame(width: 44, height: 40).glassCapsule()
        }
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
            Image(systemName: "captions.bubble.fill").font(.system(size: 17)).foregroundColor(.white)
                .frame(width: 44, height: 40).glassCapsule()
        }
    }

    private func flash(_ t: String) {
        withAnimation { note = t }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) { withAnimation { note = nil } }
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

    private func toggleControls() { withAnimation(.easeInOut(duration: 0.22)) { show.toggle() }; if show { scheduleHide() } }
    private func scheduleHide() {
        hideTask?.cancel()
        let w = DispatchWorkItem { if !scrubbing { withAnimation(.easeInOut(duration: 0.28)) { show = false } } }
        hideTask = w
        DispatchQueue.main.asyncAfter(deadline: .now() + 4, execute: w)
    }
}
