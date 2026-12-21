import WidgetKit
import Foundation

struct SurfaceEntry: TimelineEntry {
    let date: Date
    let snapshot: SurfaceSnapshot?
    let preview: Bool
    var usable: Bool { snapshot?.isUsable(at: date) == true }
}

struct SurfaceTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> SurfaceEntry { SurfaceEntry(date: Date(), snapshot: nil, preview: true) }
    func getSnapshot(in context: Context, completion: @escaping (SurfaceEntry) -> Void) {
        completion(SurfaceEntry(date: Date(), snapshot: context.isPreview ? nil : SurfaceSnapshotStore.read(), preview: context.isPreview))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SurfaceEntry>) -> Void) {
        let now = Date()
        let snapshot = SurfaceSnapshotStore.read()
        var entries = [SurfaceEntry(date: now, snapshot: snapshot, preview: false)]
        if let snapshot, snapshot.isUsable(at: now) {
            let expiry = Date(timeIntervalSince1970: Double(snapshot.validUntilMs) / 1000)
            let transitions = Set(snapshot.cards.flatMap(\.updates).map(\.atMs))
                .map { Date(timeIntervalSince1970: Double($0) / 1000) }
                .filter { $0 > now && $0 < expiry }
                .sorted()
            // Prayer schedules advance and enable the correct explicit tracking action while offline.
            entries += transitions.map { SurfaceEntry(date: $0, snapshot: snapshot, preview: false) }
            // A countdown reading "2 hr 13 min" has to be redrawn every minute to stay true.
            // Minute-dated entries cost no reload budget: WidgetKit renders each one itself and
            // never wakes this process, and they all share one snapshot, whose arrays are
            // copy-on-write, so an entry is a date and a few references.
            entries += Self.minuteTicks(from: now, until: expiry, when: snapshot.cards.contains { $0.nextAtMs != nil })
                .map { SurfaceEntry(date: $0, snapshot: snapshot, preview: false) }
            // This entry removes yesterday's details/actions even if the app never launches again.
            entries.append(SurfaceEntry(date: expiry, snapshot: snapshot, preview: false))
            let ordered = Dictionary(grouping: entries, by: \.date).values
                .compactMap(\.first).sorted { $0.date < $1.date }
            completion(Timeline(entries: ordered, policy: .after(expiry)))
        } else {
            completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(30 * 60))))
        }
    }

    /// Every minute boundary strictly after `from`, up to `until`.
    ///
    /// Bounded by `maximumMinuteTicks` so a long gap between prayers — Isha to Fajr in winter —
    /// cannot build an unbounded timeline. Running past the end simply asks for a new one.
    static func minuteTicks(from: Date, until: Date, when needed: Bool,
                            limit: Int = maximumMinuteTicks) -> [Date] {
        guard needed, until > from else { return [] }
        let start = (from.timeIntervalSince1970 / 60).rounded(.down) * 60 + 60
        let end = until.timeIntervalSince1970
        guard start < end else { return [] }
        let count = min(Int((end - start) / 60) + 1, limit)
        return (0..<count).map { Date(timeIntervalSince1970: start + Double($0) * 60) }
    }

    /// Six hours of minutes, which is what `validUntilMs` already caps the snapshot to.
    static let maximumMinuteTicks = 360
}
