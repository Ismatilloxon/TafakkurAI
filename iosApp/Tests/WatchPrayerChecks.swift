import Foundation

@main
struct WatchPrayerChecks {
    static func main() throws {
        let zone = TimeZone(identifier: "Asia/Tashkent")!
        let midnight = ISO8601DateFormatter().date(from: "2026-12-22T00:00:00+05:00")!
        func slot(_ name: String, _ time: String, hours: Int) -> SurfacePrayerSlot {
            SurfacePrayerSlot(name: name, atMs: Int64(midnight.timeIntervalSince1970 + Double(hours * 3600)) * 1000, displayTime: time)
        }
        let isha = slot("Xufton", "19:00", hours: -5)
        let fajr = slot("Bomdod", "06:00", hours: 6)
        let next = slot("Peshin", "12:00", hours: 12)
        let schedule = PrayerSchedule(language: "uz-Latn", zone: zone.identifier, slots: [next, isha, fajr])
        precondition(schedule.next(at: isha.date.addingTimeInterval(-1), in: zone) == isha)
        precondition(schedule.next(at: isha.date, in: zone) == fajr)
        precondition(schedule.next(at: midnight, in: zone) == fajr)
        precondition(schedule.today(at: midnight, in: zone) == [fajr, next])
        precondition(schedule.today(at: isha.date, in: zone) == [isha])
        precondition(schedule.next(at: fajr.date, in: zone) == next)
        precondition(schedule.next(at: next.date, in: zone) == nil)
        precondition(schedule.next(at: midnight, in: .gmt) == nil)
        precondition(schedule.transitions(after: isha.date, in: zone) == [midnight, fajr.date, next.date, midnight.addingTimeInterval(86400)])
        let empty = PrayerSchedule(language: "en", zone: zone.identifier, slots: [])
        precondition(empty.transitions(after: midnight, in: zone).isEmpty)
        precondition(empty.next(at: midnight, in: zone) == nil)
        let bytes = try JSONEncoder().encode(schedule)
        let decoded = try JSONDecoder().decode(PrayerSchedule.self, from: bytes)
        precondition(decoded == schedule)
        let wire = try JSONSerialization.jsonObject(with: bytes) as! [String: Any]
        precondition(Set(wire.keys) == ["language", "zone", "slots"])
        for item in wire["slots"] as! [[String: Any]] {
            precondition(Set(item.keys) == ["name", "atMs", "displayTime"])
        }
        let snapshotJSON = """
        {"schemaVersion":1,"userId":"local","localDate":"2026-12-21","language":"uz-Latn","generatedAtMs":1,"validUntilMs":2,"signedIn":true,"cards":[],"sessions":[],"strings":{},"prayerSchedule":[{"name":"Bomdod","displayTime":"06:00","atMs":\(fajr.atMs)}]}
        """
        let snapshot = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(snapshotJSON.utf8))
        precondition(snapshot.prayerSchedule == [fajr])
        let newYork = TimeZone(identifier: "America/New_York")!
        let spring = ISO8601DateFormatter().date(from: "2026-03-08T00:00:00-05:00")!
        let dstSlot = SurfacePrayerSlot(name: "Fajr", atMs: Int64(spring.timeIntervalSince1970 + 18000) * 1000, displayTime: "06:00")
        let dst = PrayerSchedule(language: "en", zone: newYork.identifier, slots: [dstSlot])
        precondition(dst.transitions(after: spring, in: newYork).last == spring.addingTimeInterval(23 * 3600))
        let cards = SurfaceKind.allCases.map { kind in
            """
            {"kind":"\(kind.rawValue)","title":"\(kind.rawValue)","subtitle":"summary","detail":"private-detail","route":"private-route","items":[{"id":"private-id","title":"\(kind == .balance ? "axis" : "private-item")","subtitle":"private-text","route":"private-link","completed":true,"value":0.42}],"actions":[{"title":"private-action","command":"private-command","symbol":"play"}]}
            """
        }.joined(separator: ",")
        let sample = """
        {"schemaVersion":1,"userId":"private-owner","localDate":"2026-12-22","language":"uz-Latn","generatedAtMs":\(Int64(midnight.timeIntervalSince1970) * 1000),"validUntilMs":\(Int64(midnight.timeIntervalSince1970 + 3600) * 1000),"signedIn":true,"cards":[\(cards)],"sessions":[],"strings":{}}
        """
        let source = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(sample.utf8))
        let summaries = WatchSummaries(source, now: midnight, timeZone: zone)
        let encoded = try JSONEncoder().encode(summaries)
        precondition(!String(decoding: encoded, as: UTF8.self).contains("private-"))
        let received = try JSONDecoder().decode(WatchSummaries.self, from: encoded)
        let visible = received.visible(at: midnight, in: zone)
        precondition(Set(visible.map(\.kind)) == Set(SurfaceKind.allCases).subtracting([.prayer]))
        precondition(visible.flatMap(\.dimensions).map(\.value) == [0.42])
        precondition(received.visible(at: midnight, in: .gmt).isEmpty)
        precondition(received.visible(at: midnight.addingTimeInterval(3600), in: zone).isEmpty)
        let logout = sample.replacingOccurrences(of: "\"signedIn\":true", with: "\"signedIn\":false")
        let cleared = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(logout.utf8))
        precondition(WatchSummaries(cleared, now: midnight, timeZone: zone).cards.isEmpty)
        for language in ["en", "uz-Cyrl", "uz-Latn", "ru"] {
            let data = try Data(contentsOf: URL(fileURLWithPath: "iosApp/WatchUI/\(language).lproj/Watch.strings"))
            let strings = try PropertyListSerialization.propertyList(from: data, format: nil) as! [String: String]
            let base = ["next", "next.description", "today", "today.description", "refresh", "error",
                        "summary.refresh", "summary.description"]
            precondition(Set(strings.keys) == Set(base + visible.map { $0.kind.titleKey }))
            precondition(strings.values.allSatisfy { !$0.isEmpty })
        }
        print("WatchPrayerChecks passed: rollover, expiry, time zones, DST, payload, nine summaries, privacy, logout and four languages")
    }
}
