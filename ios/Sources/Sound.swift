import Foundation
import AVFoundation

/// أصوات الواجهة تُولَّد برمجيًا (نفس أصوات نسخة التلفاز): نقرة، تنقّل، وافتتاحية.
final class Sound {
    static let shared = Sound()
    private let sr = 44100
    private var players: [String: [AVAudioPlayer]] = [:]
    private var idx: [String: Int] = [:]
    private var last: [String: CFTimeInterval] = [:]
    private var ready = false

    var enabled: Bool { UserDefaults.standard.object(forKey: "uiSound") as? Bool ?? true }
    var pack: Int { UserDefaults.standard.integer(forKey: "uiSoundPack") }

    init() {
        DispatchQueue.global(qos: .utility).async { [self] in
            var map: [String: Data] = [:]
            for k in 0...2 {
                let (m, c) = packs(k)
                map["move\(k)"] = wav(m); map["click\(k)"] = wav(c)
            }
            map["splash"] = wav(splashSound())
            var pl: [String: [AVAudioPlayer]] = [:]
            for (name, data) in map {
                let n = name == "splash" ? 1 : 3
                pl[name] = (0..<n).compactMap { _ in
                    let p = try? AVAudioPlayer(data: data); p?.prepareToPlay()
                    p?.volume = name.hasPrefix("move") ? 0.5 : (name == "splash" ? 0.6 : 0.7)
                    return p
                }
            }
            DispatchQueue.main.async { self.players = pl; self.ready = true }
        }
    }

    private func play(_ name: String, gap: CFTimeInterval = 0, force: Bool = false) {
        guard (enabled || force), ready, let arr = players[name], !arr.isEmpty else { return }
        let now = CACurrentMediaTime()
        if now - (last[name] ?? 0) < gap { return }
        last[name] = now
        let i = (idx[name] ?? 0) % arr.count
        idx[name] = i + 1
        arr[i].currentTime = 0; arr[i].play()
    }

    func click() { play("click\(min(max(pack, 0), 2))", gap: 0.09) }
    func move() { play("move\(min(max(pack, 0), 2))", gap: 0.055) }
    func splash() { play("splash", force: false) }
    func preview(_ k: Int) { play("click\(k)") }
    var isReady: Bool { ready }

    // MARK: توليد
    private func i16(_ v: Double) -> Int16 { Int16(max(-32767, min(32767, v * 32767))) }

    private func packs(_ k: Int) -> ([Int16], [Int16]) {
        switch k {
        case 1: return (bloop(1050, 1500, 0.085, 0.30), mix(bloop(880, 1320, 0.14, 0.40), bloop(1250, 1750, 0.17, 0.36), 0.07))
        case 2: return (drop(0.035, 2600, 0.26), mix(drop(0.09, 2100, 0.42), drop(0.11, 2900, 0.36), 0.075))
        default: return (tone([(1318.5, 1.0), (2637.0, 0.18)], 0.055, 0.30), mix(tone([(659.3, 1.0), (1318.5, 0.22)], 0.16, 0.42), tone([(987.8, 1.0), (1975.6, 0.2)], 0.20, 0.38), 0.045))
        }
    }

    private func tone(_ parts: [(Double, Double)], _ sec: Double, _ amp: Double) -> [Int16] {
        let n = Int(Double(sr) * sec); let norm = parts.reduce(0) { $0 + $1.1 }
        return (0..<n).map { i in
            let t = Double(i) / Double(sr)
            let env = min(t / 0.004, 1) * exp(-t * (5.5 / sec))
            var v = 0.0
            for (f, a) in parts { v += a * sin(2 * .pi * f * t) }
            return i16(v / norm * env * amp)
        }
    }

    private func bloop(_ f0: Double, _ f1: Double, _ sec: Double, _ amp: Double) -> [Int16] {
        let n = Int(Double(sr) * sec); var ph = 0.0
        return (0..<n).map { i in
            let t = Double(i) / Double(sr)
            let f = f1 + (f0 - f1) * exp(-t * 38)
            ph += 2 * .pi * f / Double(sr)
            let env = min(t / 0.003, 1) * exp(-t * (6 / sec))
            let v = sin(ph) + 0.22 * sin(ph * 2.76) * exp(-t * 30) + 0.1 * sin(ph * 5.4) * exp(-t * 55)
            return i16(v / 1.32 * env * amp)
        }
    }

    private func drop(_ sec: Double, _ f: Double, _ amp: Double) -> [Int16] {
        let n = Int(Double(sr) * sec); var lp = 0.0
        var g = SystemRandomNumberGenerator()
        return (0..<n).map { i in
            let t = Double(i) / Double(sr)
            let env = min(t / 0.0015, 1) * exp(-t * (7 / sec))
            lp += 0.35 * (Double.random(in: -1...1, using: &g) - lp)
            let v = 0.55 * lp * 2.2 + 0.45 * sin(2 * .pi * f * t) * exp(-t * 60)
            return i16(v * env * amp)
        }
    }

    private func mix(_ a: [Int16], _ b: [Int16], _ delay: Double) -> [Int16] {
        let off = Int(Double(sr) * delay)
        var out = [Int16](repeating: 0, count: max(a.count, b.count + off))
        for i in a.indices { out[i] = a[i] }
        for i in b.indices { out[i + off] = Int16(max(-32767, min(32767, Int(out[i + off]) + Int(b[i])))) }
        return out
    }

    /// حفيف حرير ثم رنين هادئ عند ظهور الشعار (نفس صوت الشاشة).
    private func splashSound() -> [Int16] {
        let n = Int(Double(sr) * 2.4)
        var out = [Double](repeating: 0, count: n)
        var lp = 0.0
        var g = SystemRandomNumberGenerator()
        for i in 0..<Int(Double(sr) * 0.9) {
            let t = Double(i) / Double(sr), x = t / 0.9
            let env = pow(sin(.pi * x), 2)
            let k = 0.04 + 0.22 * sin(.pi * x)
            lp += k * (Double.random(in: -1...1, using: &g) - lp)
            out[i] += lp * env * 0.55
        }
        let start = Int(Double(sr) * 1.05)
        for i in start..<n {
            let t = Double(i - start) / Double(sr)
            let env = min(t / 0.015, 1) * exp(-t * 3.2)
            let v = sin(2 * .pi * 523.25 * t) + 0.7 * sin(2 * .pi * 784 * t) + 0.45 * sin(2 * .pi * 1046.5 * t) + 0.12 * sin(2 * .pi * 2093 * t) * exp(-t * 6)
            out[i] += v / 2.3 * env * 0.42
        }
        return out.map { i16($0) }
    }

    private func wav(_ pcm: [Int16]) -> Data {
        var d = Data()
        func u32(_ v: UInt32) { var x = v.littleEndian; d.append(Data(bytes: &x, count: 4)) }
        func u16(_ v: UInt16) { var x = v.littleEndian; d.append(Data(bytes: &x, count: 2)) }
        d.append("RIFF".data(using: .ascii)!); u32(UInt32(36 + pcm.count * 2)); d.append("WAVEfmt ".data(using: .ascii)!)
        u32(16); u16(1); u16(1); u32(UInt32(sr)); u32(UInt32(sr * 2)); u16(2); u16(16)
        d.append("data".data(using: .ascii)!); u32(UInt32(pcm.count * 2))
        for s in pcm { u16(UInt16(bitPattern: s)) }
        return d
    }
}
