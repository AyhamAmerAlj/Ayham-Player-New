import SwiftUI
import PhotosUI

struct Profile: Identifiable, Codable, Hashable {
    var id: String
    var name: String
    var avatar: Int          // فهرس الصورة الجاهزة، أو -1 إذا كانت صورة من المعرض
    static func photoURL(_ id: String) -> URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("avatar_\(id).jpg")
    }
}

let avatarPresets: [(Color, Color, String)] = [
    (Color(hex: 0x8B5CF6), Color(hex: 0x4C1D95), "😀"), (Color(hex: 0xEC4899), Color(hex: 0x831843), "😎"),
    (Color(hex: 0xF59E0B), Color(hex: 0x92400E), "🦁"), (Color(hex: 0x10B981), Color(hex: 0x064E3B), "🦊"),
    (Color(hex: 0x3B82F6), Color(hex: 0x1E3A8A), "🚀"), (Color(hex: 0xEF4444), Color(hex: 0x7F1D1D), "🎬"),
    (Color(hex: 0x14B8A6), Color(hex: 0x134E4A), "🐼"), (Color(hex: 0xA855F7), Color(hex: 0x581C87), "👑"),
]

struct AvatarView: View {
    let profile: Profile
    var size: CGFloat = 44
    var image: UIImage? = nil
    var version = 0
    var body: some View {
        Group {
            if profile.avatar < 0, let ui = image {
                Image(uiImage: ui).resizable().scaledToFill()
            } else if profile.avatar < 0, let img = UIImage(contentsOfFile: Profile.photoURL(profile.id).path) {
                Image(uiImage: img).resizable().scaledToFill()
            } else {
                let p = avatarPresets[min(max(profile.avatar, 0), avatarPresets.count - 1)]
                ZStack {
                    LinearGradient(colors: [p.0, p.1], startPoint: .topLeading, endPoint: .bottomTrailing)
                    Text(p.2).font(.system(size: size * 0.5))
                }
            }
        }
        .frame(width: size, height: size).clipShape(Circle())
        .overlay(Circle().stroke(Color.white.opacity(0.35), lineWidth: 2))
        .id("\(profile.id)-\(profile.avatar)-\(version)")
    }
}

/// «من يشاهد؟» عند الفتح إذا كان هناك أكثر من ملف شخصي.
struct ProfileGate: View {
    @EnvironmentObject var store: Store
    let onPick: () -> Void
    var body: some View {
        ZStack {
            Backdrop()
            VStack(spacing: 28) {
                Text("من يشاهد؟").font(.custom("Cairo-Bold", size: 30)).foregroundColor(.white)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 110), spacing: 20)], spacing: 22) {
                    ForEach(store.profiles) { p in
                        Button { store.switchProfile(p.id); onPick() } label: {
                            VStack(spacing: 10) {
                                AvatarView(profile: p, size: 92)
                                Text(p.name).font(.custom("Cairo-SemiBold", size: 15)).foregroundColor(.white).lineLimit(1)
                            }
                        }.buttonStyle(PressStyle())
                    }
                }.padding(.horizontal, 30)
            }
        }
    }
}

struct ProfilesView: View {
    @EnvironmentObject var store: Store
    @State private var editing: Profile?
    @State private var adding = false

    var body: some View {
        ZStack {
            Backdrop()
            List {
                Section {
                    ForEach(store.profiles) { p in
                        HStack(spacing: 14) {
                            AvatarView(profile: p, size: 46)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(p.name).font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                                if p.id == store.activeID { Text("الملف النشط").font(.system(size: 12)).foregroundColor(.accent2) }
                            }
                            Spacer()
                            if p.id != store.activeID {
                                Button("تبديل") { store.switchProfile(p.id) }.buttonStyle(.bordered).tint(.accent2)
                            }
                            Button { editing = p } label: { Image(systemName: "pencil").foregroundColor(.white) }.buttonStyle(.plain).padding(.leading, 6)
                        }
                        .swipeActions { if p.id != "main" { Button(role: .destructive) { store.deleteProfile(p.id) } label: { Label("حذف", systemImage: "trash") } } }
                    }
                }.listRowBackground(Color.white.opacity(0.06))
                Section {
                    Button { adding = true } label: { Label("إضافة ملف شخصي", systemImage: "plus.circle.fill") }
                }.listRowBackground(Color.white.opacity(0.06))
            }.scrollContentBackground(.hidden)
        }
        .navigationTitle("الملفات الشخصية").navigationBarTitleDisplayMode(.inline)
        .sheet(item: $editing) { p in ProfileEditor(profile: p, isNew: false).environmentObject(store) }
        .sheet(isPresented: $adding) { ProfileEditor(profile: Profile(id: "", name: "", avatar: Int.random(in: 0..<avatarPresets.count)), isNew: true).environmentObject(store) }
    }
}

struct ProfileEditor: View {
    @EnvironmentObject var store: Store
    @Environment(\.dismiss) var dismiss
    @State var profile: Profile
    let isNew: Bool
    @State private var pick: PhotosPickerItem?
    @State private var photoData: Data?
    @State private var ver = 0

    var body: some View {
        NavigationStack {
            ZStack {
                Backdrop()
                ScrollView {
                    VStack(spacing: 22) {
                        AvatarView(profile: profile, size: 120, image: photoData.flatMap { UIImage(data: $0) }, version: ver).padding(.top, 20)
                        TextField("", text: $profile.name, prompt: Text("اسم الملف الشخصي").foregroundColor(.white.opacity(0.45)))
                            .font(.system(size: 18, weight: .semibold)).foregroundColor(.white).multilineTextAlignment(.center)
                            .padding(14).glass(radius: 14).padding(.horizontal, 24)

                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 4), spacing: 12) {
                            ForEach(0..<avatarPresets.count, id: \.self) { i in
                                Button { profile.avatar = i; photoData = nil; ver += 1 } label: {
                                    AvatarView(profile: Profile(id: "preset", name: "", avatar: i), size: 62)
                                        .overlay(Circle().stroke(Color.accent2, lineWidth: profile.avatar == i ? 4 : 0))
                                }.buttonStyle(PressStyle())
                            }
                        }.padding(.horizontal, 24)

                        PhotosPicker(selection: $pick, matching: .images) {
                            Label("اختيار صورة من الصور", systemImage: "photo.on.rectangle.angled").font(.system(size: 15, weight: .bold)).foregroundColor(.white)
                                .padding(.horizontal, 20).padding(.vertical, 12).glassCapsule()
                        }
                    }.padding(.bottom, 40)
                }
            }
            .navigationTitle(isNew ? "ملف جديد" : "تعديل الملف").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("إلغاء") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("حفظ") { save() }.disabled(profile.name.trimmingCharacters(in: .whitespaces).isEmpty) }
            }
            .onChange(of: pick) { item in
                guard let item = item else { return }
                Task {
                    if let d = try? await item.loadTransferable(type: Data.self), let ui = UIImage(data: d) {
                        let side: CGFloat = 400
                        let scale = max(side / ui.size.width, side / ui.size.height)
                        let sz = CGSize(width: ui.size.width * scale, height: ui.size.height * scale)
                        let r = UIGraphicsImageRenderer(size: CGSize(width: side, height: side))
                        let out = r.image { _ in ui.draw(in: CGRect(x: (side - sz.width) / 2, y: (side - sz.height) / 2, width: sz.width, height: sz.height)) }
                        photoData = out.jpegData(compressionQuality: 0.85); profile.avatar = -1; ver += 1
                    }
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func save() {
        var p = profile
        p.name = p.name.trimmingCharacters(in: .whitespaces)
        if isNew { p = store.addProfile(name: p.name, avatar: p.avatar) } else { store.updateProfile(p) }
        if p.avatar < 0, let d = photoData { try? d.write(to: Profile.photoURL(p.id)) }
        dismiss()
    }
}
