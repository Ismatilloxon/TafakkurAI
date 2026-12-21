import SwiftUI

enum PrayerCache {
    private static var file: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: "group.com.example.tafakkurai.TafakkurAI")?
            .appendingPathComponent("prayer-times-v1.json")
    }

    static func read() -> PrayerSchedule? {
        guard let file, let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode(PrayerSchedule.self, from: data)
    }

    static func save(_ schedule: PrayerSchedule) throws {
        guard let file else { throw CocoaError(.fileNoSuchFile) }
        try JSONEncoder().encode(schedule).write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        var url = file
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? url.setResourceValues(values)
    }
}

enum PrayerStyle {
    static let gold = Color(red: 0.902, green: 0.800, blue: 0.627)
    static let night = Color(red: 0.078, green: 0.094, blue: 0.149)

    static func text(_ key: String, _ schedule: PrayerSchedule?) -> String {
        let bundle = schedule.flatMap { Bundle.main.path(forResource: $0.language, ofType: "lproj") }
            .flatMap { Bundle(path: $0) } ?? .main
        return bundle.localizedString(forKey: key, value: nil, table: "Watch")
    }
}

struct PrayerCountdown: View {
    let now: Date
    let prayer: SurfacePrayerSlot

    var body: some View {
        Text(timerInterval: now...max(now, prayer.date), countsDown: true)
            .monospacedDigit()
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}
