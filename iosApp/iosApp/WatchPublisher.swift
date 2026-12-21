import Foundation
import WatchConnectivity

/// The newest schedule replaces the previous one, including an empty schedule on logout.
@MainActor
final class WatchPublisher: NSObject, WCSessionDelegate {
    static let shared = WatchPublisher()
    private struct Payload: Equatable {
        let schedule: PrayerSchedule
        let summaries: WatchSummaries
    }
    private var latest: Payload?
    private var lastSent: Payload?

    func publish(_ schedule: PrayerSchedule, summaries: WatchSummaries) {
        guard WCSession.isSupported() else { return }
        latest = Payload(schedule: schedule, summaries: summaries)
        let session = WCSession.default
        if session.delegate == nil {
            session.delegate = self
            session.activate()
        } else if session.activationState == .notActivated {
            session.activate()
        } else {
            send()
        }
    }

    private func send() {
        let session = WCSession.default
        guard session.activationState == .activated, session.isPaired, session.isWatchAppInstalled,
              let latest, latest != lastSent else { return }
        do {
            let encoder = JSONEncoder()
            try session.updateApplicationContext([
                PrayerSchedule.contextKey: try encoder.encode(latest.schedule),
                WatchSummaries.contextKey: try encoder.encode(latest.summaries)
            ])
            lastSent = latest
        } catch {
            // Keep the newest schedule pending for the next refresh.
            lastSent = nil
        }
    }

    nonisolated func session(_ session: WCSession, activationDidCompleteWith state: WCSessionActivationState, error: Error?) {
        Task { @MainActor in self.send() }
    }
    nonisolated func sessionWatchStateDidChange(_ session: WCSession) {
        Task { @MainActor in self.lastSent = nil; self.send() }
    }
    nonisolated func sessionDidBecomeInactive(_ session: WCSession) {}
    nonisolated func sessionDidDeactivate(_ session: WCSession) {
        Task { @MainActor in self.lastSent = nil; WCSession.default.activate() }
    }
}
