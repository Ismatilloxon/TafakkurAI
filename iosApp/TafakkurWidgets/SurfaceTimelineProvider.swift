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
            // This entry removes yesterday's details/actions even if the app never launches again.
            entries.append(SurfaceEntry(date: expiry, snapshot: snapshot, preview: false))
            completion(Timeline(entries: entries, policy: .after(expiry)))
        } else {
            completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(30 * 60))))
        }
    }
}
