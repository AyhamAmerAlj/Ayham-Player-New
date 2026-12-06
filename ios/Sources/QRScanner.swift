import SwiftUI
import AVFoundation

/// يقرأ رمز حساب أيهم: ayham://login?s=..&u=..&p=.. أو رابط get.php?username=&password=
func parseAccountQR(_ text: String) -> (server: String, user: String, pass: String)? {
    let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
    guard let comps = URLComponents(string: t) else { return nil }
    let q = Dictionary((comps.queryItems ?? []).map { ($0.name, $0.value ?? "") }, uniquingKeysWith: { a, _ in a })
    if comps.scheme == "ayham", let s = q["s"], let u = q["u"], let p = q["p"], !u.isEmpty, !p.isEmpty {
        return (s, u, p)
    }
    if let u = q["username"], let p = q["password"], !u.isEmpty, !p.isEmpty, let sch = comps.scheme, let host = comps.host {
        let port = comps.port.map { ":\($0)" } ?? ""
        return ("\(sch)://\(host)\(port)", u, p)
    }
    return nil
}

struct QRScannerView: UIViewControllerRepresentable {
    let onCode: (String) -> Void
    func makeUIViewController(context: Context) -> ScannerVC { let v = ScannerVC(); v.onCode = onCode; return v }
    func updateUIViewController(_ vc: ScannerVC, context: Context) {}
}

final class ScannerVC: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onCode: ((String) -> Void)?
    private let session = AVCaptureSession()
    private var preview: AVCaptureVideoPreviewLayer?
    private var done = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: setup()
        case .notDetermined: AVCaptureDevice.requestAccess(for: .video) { ok in DispatchQueue.main.async { ok ? self.setup() : self.message("اسمح للكاميرا من إعدادات الآيفون") } }
        default: message("اسمح للكاميرا من إعدادات الآيفون")
        }
    }

    private func message(_ t: String) {
        let l = UILabel(); l.text = t; l.textColor = .white; l.numberOfLines = 0; l.textAlignment = .center
        l.frame = view.bounds.insetBy(dx: 30, dy: 0); l.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(l)
    }

    private func setup() {
        guard let dev = AVCaptureDevice.default(for: .video), let input = try? AVCaptureDeviceInput(device: dev), session.canAddInput(input) else { message("الكاميرا غير متاحة"); return }
        session.addInput(input)
        let out = AVCaptureMetadataOutput()
        guard session.canAddOutput(out) else { return }
        session.addOutput(out)
        out.setMetadataObjectsDelegate(self, queue: .main)
        out.metadataObjectTypes = [.qr]
        let p = AVCaptureVideoPreviewLayer(session: session)
        p.videoGravity = .resizeAspectFill; p.frame = view.bounds
        view.layer.insertSublayer(p, at: 0); preview = p
        DispatchQueue.global(qos: .userInitiated).async { self.session.startRunning() }
    }

    override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); preview?.frame = view.bounds }
    override func viewWillDisappear(_ animated: Bool) { super.viewWillDisappear(animated); if session.isRunning { session.stopRunning() } }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objs: [AVMetadataObject], from: AVCaptureConnection) {
        guard !done, let s = (objs.first as? AVMetadataMachineReadableCodeObject)?.stringValue else { return }
        done = true
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        onCode?(s)
    }
}
