import WatchConnectivity
import SwiftUI
import WidgetKit

@MainActor
final class WatchReceiver: NSObject, ObservableObject, WCSessionDelegate {
    @Published private(set) var schedule = PrayerCache.read()
    @Published private(set) var summaries = SummaryCache.read()
    @Published private(set) var failed = false

    override init() {
        super.init()
        WCSession.default.delegate = self
        WCSession.default.activate()
    }

    func refresh() {
        let session = WCSession.default
        guard session.activationState == .activated else {
            if session.activationState == .notActivated { session.activate() }
            return
        }
        let context = session.receivedApplicationContext
        guard let data = context[PrayerSchedule.contextKey] as? Data else { return }
        let decoder = JSONDecoder()
        var changed = false
        defer { if changed { WidgetCenter.shared.reloadAllTimelines() } }
        do {
            let incoming = try decoder.decode(PrayerSchedule.self, from: data)
            if schedule != incoming || failed {
                try PrayerCache.save(incoming)
                schedule = incoming
                changed = true
            }
            let batch = try (context[WatchSummaries.contextKey] as? Data).map {
                try decoder.decode(WatchSummaries.self, from: $0)
            }
            if summaries != batch || failed {
                if let batch, !batch.cards.isEmpty {
                    try SummaryCache.save(batch)
                } else {
                    SummaryCache.clear()
                }
                summaries = batch
                changed = true
            }
            failed = false
        } catch {
            // Never fall back to the previous account after a failed replacement.
            SummaryCache.clear()
            summaries = nil
            changed = true
            failed = true
        }
    }

    func receiveBackgroundUpdate() async {
        let session = WCSession.default
        // Give activation and pending delegate callbacks time to finish before
        // returning the WatchConnectivity background task to the system.
        for _ in 0..<40 {
            if session.activationState == .activated && !session.hasContentPending { break }
            do { try await Task.sleep(for: .milliseconds(100)) } catch { return }
        }
        refresh()
    }

    nonisolated func session(_ session: WCSession, activationDidCompleteWith state: WCSessionActivationState, error: Error?) {
        Task { @MainActor in
            self.failed = error != nil
            if state == .activated { self.refresh() }
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String: Any]) {
        Task { @MainActor in self.refresh() }
    }
}
