import SwiftUI

struct LoginView: View {
    @EnvironmentObject var store: Store
    @State private var qrMode = false
    @State private var scanning = false
    @State private var simple = false
    @State private var server = ""
    @State private var user = ""
    @State private var pass = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        ZStack {
            Backdrop()
            ScrollView {
                VStack(spacing: 18) {
                    Image(systemName: "play.tv.fill").font(.system(size: 54)).foregroundStyle(LinearGradient(colors: [.accent, .accent2], startPoint: .top, endPoint: .bottom)).padding(.top, 60)
                    Text("Ayham Player").font(.system(size: 30, weight: .black)).foregroundColor(.white)
                    Text("سجّل دخولك باشتراكك").font(.system(size: 15)).foregroundColor(.dim)

                    HStack(spacing: 10) {
                        Chip(text: "تسجيل عادي", selected: !qrMode) { qrMode = false; error = nil }
                        Chip(text: "📷 تسجيل بـ QR", selected: qrMode) { qrMode = true; error = nil }
                    }.padding(.top, 6)

                    if qrMode { qrSection } else {
                    HStack(spacing: 10) {
                        Chip(text: "مع الهوست", selected: !simple) { simple = false; error = nil }
                        Chip(text: "مستخدم وكلمة مرور", selected: simple) { simple = true; error = nil }
                    }.padding(.top, 6)

                    VStack(spacing: 12) {
                        if !simple {
                            field("عنوان السيرفر (مثال: http://example.com:8080)", text: $server, secure: false, ltr: true)
                        }
                        field("اسم المستخدم", text: $user, secure: false, ltr: true)
                        field("كلمة المرور", text: $pass, secure: true, ltr: true)
                    }.padding(.top, 6)

                    if simple {
                        Text(store.knownHosts.isEmpty ? "هذا الخيار يحتاج سيرفرًا محفوظًا: سجّل مرة واحدة بالهوست، وبعدها يكفيك الاسم والرمز." : "سيجرّب التطبيق السيرفرات المحفوظة بالترتيب (\(store.knownHosts.count)).")
                            .font(.system(size: 12)).foregroundColor(.dim).multilineTextAlignment(.center)
                    }

                    if let e = error {
                        Text(e).font(.system(size: 14, weight: .semibold)).foregroundColor(Color(hex: 0xFFB347)).multilineTextAlignment(.center)
                    }

                    Button {
                        Task {
                            busy = true; error = nil
                            if user.trimmingCharacters(in: .whitespaces).isEmpty || pass.isEmpty { error = "اكتب اسم المستخدم وكلمة المرور (الحقل الأخير فارغ)"; busy = false; return }
                            error = await store.signIn(server: simple ? nil : server, user: user, pass: pass)
                            busy = false
                        }
                    } label: {
                        HStack {
                            if busy { ProgressView().tint(.white) }
                            Text(busy ? "جارٍ الاتصال…" : "دخول").font(.system(size: 18, weight: .bold))
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 14).foregroundColor(.white)
                        .background(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing))
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }.disabled(busy).padding(.top, 8)
                    }
                    if qrMode, let e = error {
                        Text(e).font(.system(size: 14, weight: .semibold)).foregroundColor(Color(hex: 0xFFB347)).multilineTextAlignment(.center)
                    }
                }
                .padding(.horizontal, 24).padding(.bottom, 40)
            }
        }
    }

    @ViewBuilder
    private var qrSection: some View {
        VStack(spacing: 14) {
            Image(systemName: "qrcode.viewfinder").font(.system(size: 70)).foregroundColor(.accent2).padding(.top, 10)
            Text("افتح تطبيق أيهم على التلفاز أو الأندرويد ← الإعدادات ← الحساب والتطبيق ← «رمز QR لحسابي»، ثم وجّه الكاميرا عليه.")
                .font(.system(size: 14)).foregroundColor(.dim).multilineTextAlignment(.center)
            Button { error = nil; scanning = true } label: {
                HStack { if busy { ProgressView().tint(.white) }; Text(busy ? "جارٍ الدخول…" : "مسح الرمز").font(.system(size: 18, weight: .bold)) }
                    .frame(maxWidth: .infinity).padding(.vertical, 14).foregroundColor(.white)
                    .background(LinearGradient(colors: [.accent, .accent2], startPoint: .leading, endPoint: .trailing))
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }.disabled(busy)
            Button("لصق الرمز من الحافظة") {
                if let t = UIPasteboard.general.string { handleScan(t) } else { error = "الحافظة فارغة" }
            }.font(.system(size: 14)).foregroundColor(.accent2)
        }
        .fullScreenCover(isPresented: $scanning) {
            ZStack(alignment: .topLeading) {
                QRScannerView { code in scanning = false; handleScan(code) }.ignoresSafeArea()
                Button { scanning = false } label: {
                    Image(systemName: "xmark").font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                        .frame(width: 38, height: 38).background(Color.black.opacity(0.55)).clipShape(Circle())
                }.padding(16)
            }
        }
    }

    private func handleScan(_ text: String) {
        guard let c = parseAccountQR(text) else { error = "الرمز غير معروف. استخدم «رمز QR لحسابي» من إعدادات تطبيق أيهم."; return }
        Task {
            busy = true; error = nil
            error = await store.signIn(server: c.server, user: c.user, pass: c.pass)
            busy = false
        }
    }

    private func field(_ placeholder: String, text: Binding<String>, secure: Bool, ltr: Bool) -> some View {
        Group {
            if secure { SecureField("", text: text, prompt: Text(placeholder).foregroundColor(.white.opacity(0.45))) } else { TextField("", text: text, prompt: Text(placeholder).foregroundColor(.white.opacity(0.45))) }
        }
        .textInputAutocapitalization(.never).autocorrectionDisabled()
        .keyboardType(secure ? .default : .URL)
        .foregroundColor(.white).padding(14)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.white.opacity(0.09)))
        .environment(\.layoutDirection, ltr ? .leftToRight : .rightToLeft)
    }
}
