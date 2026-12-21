import Foundation

/// Public prayer schedule sent to the paired watch. Never include card actions,
/// prayer completion status, coordinates, account identifiers or private summaries.
struct PrayerSchedule: Codable, Equatable {
    static let contextKey = "tafakkur.prayers.v1"
    let language: String
    let zone: String
    let slots: [SurfacePrayerSlot]

    init(language: String, zone: String, slots: [SurfacePrayerSlot]) {
        self.language = language
        self.zone = zone
        self.slots = slots.sorted { $0.atMs < $1.atMs }
    }

    func next(at date: Date, in zone: TimeZone = .current) -> SurfacePrayerSlot? {
        guard self.zone == zone.identifier else { return nil }
        return slots.first { $0.date > date }
    }

    func today(at date: Date, in zone: TimeZone = .current) -> [SurfacePrayerSlot] {
        guard self.zone == zone.identifier else { return [] }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return slots.filter { calendar.isDate($0.date, inSameDayAs: date) }
    }

    // Refresh at actual prayer times and civil midnight, including on 23/25-hour days.
    func transitions(after date: Date, in zone: TimeZone = .current) -> [Date] {
        guard self.zone == zone.identifier else { return [] }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let days = Set(slots.map { calendar.startOfDay(for: $0.date) })
        let midnights = days.compactMap { calendar.date(byAdding: .day, value: 1, to: $0) }
        return Set(slots.map(\.date) + midnights).filter { $0 > date }.sorted()
    }
}

struct SurfacePrayerSlot: Codable, Identifiable, Equatable {
    let name: String
    let atMs: Int64
    let displayTime: String
    var id: Int64 { atMs }
    var date: Date { Date(timeIntervalSince1970: Double(atMs) / 1000) }
}
