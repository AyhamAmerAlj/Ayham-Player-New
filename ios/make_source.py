#!/usr/bin/env python3
"""يولّد ios/source.json (مصدر بصيغة AltStore/SideStore/Esign) لآخر نسخة IPA."""
import json, sys, datetime
build, size = sys.argv[1], int(sys.argv[2])
repo = "AyhamAmerAlj/Ayham-Player-New"
raw = f"https://raw.githubusercontent.com/{repo}/main/ios"
url = f"https://github.com/{repo}/releases/download/ios-build-{build}/AyhamPlayer-iOS.ipa"
today = datetime.date.today().isoformat()
desc = "مشغّل اشتراكات IPTV بتصميم سينمائي: أفلام ومسلسلات وقنوات مباشرة، مشغّل شامل (MKV وغيره)، ملفات الترجمة، الدخول بـQR."
app = {
    "name": "Ayham Player",
    "bundleIdentifier": "com.ayham.player",
    "developerName": "Ayham",
    "subtitle": "مشغّل IPTV سينمائي",
    "localizedDescription": desc,
    "iconURL": f"{raw}/Resources/Assets.xcassets/AppIcon.appiconset/icon-1024.png",
    "tintColor": "7C3AED",
    "screenshotURLs": [],
    # حقول النسخة الأحدث على مستوى التطبيق (للتوافق مع العملاء القدامى)
    "version": "1.0", "versionDate": today, "versionDescription": f"نسخة {build}",
    "downloadURL": url, "size": size,
    "versions": [{"version": "1.0", "buildVersion": build, "date": today, "localizedDescription": f"نسخة {build}", "downloadURL": url, "size": size}],
    "appPermissions": {"entitlements": [], "privacy": {"NSCameraUsageDescription": "لمسح رمز QR وتسجيل الدخول"}},
}
src = {"name": "Ayham Player", "identifier": "com.ayham.player.source", "subtitle": "مصدر تحديثات أيهم بلير",
       "description": "أضف هذا المصدر ليظهر التطبيق وتصلك تحديثاته تلقائيًا.",
       "iconURL": app["iconURL"], "tintColor": "7C3AED", "sourceURL": f"{raw}/source.json", "apps": [app], "news": []}
json.dump(src, open("ios/source.json", "w"), ensure_ascii=False, indent=2)
