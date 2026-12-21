import ActivityKit
import Foundation
import Shared
import WidgetKit

/// Main-process adapter. The extension has no access to the app's database or credentials.
@MainActor
final class NativeSurfaceCoordinator {
    static let shared = NativeSurfaceCoordinator()
    private var installed = false
    private var latest: SurfaceSnapshot?
    private var lastWidgetExpiryMs: Int64 = 0
    private var lastWidgetContent: Data?
    private var reconcileTask: _Concurrency.Task<Void, Never>?

    @discardableResult func start() -> Bool {
        guard !installed else { return true }
        guard LocalDataProtection.configure() else { return false }
        MainViewControllerKt.initializeIosApp()
        installed = true
        NativeSurfaceBridge.shared.installPublisher { [weak self] json in
            self?.receive(json)
        }
        return true
    }

    func refresh() {
        guard start() else { return }
        NativeSurfaceBridge.shared.refresh()
        receive(NativeSurfaceBridge.shared.snapshotJson())
    }

    func open(_ url: URL) {
        guard url.scheme == "tafakkur", url.host == "surface", start() else { return }
        NativeSurfaceBridge.shared.openUrl(url: url.absoluteString)
    }

    func perform(_ command: String) async -> Bool {
        guard start(), let snapshotData = NativeSurfaceBridge.shared.snapshotJson().data(using: .utf8),
              let snapshot = try? JSONDecoder().decode(SurfaceSnapshot.self, from: snapshotData),
              snapshot.permits(commandJSON: command) else { return false }
        let accepted = NativeSurfaceBridge.shared.handleCommand(commandJson: command)
        NativeSurfaceBridge.shared.refresh()
        receive(NativeSurfaceBridge.shared.snapshotJson())
        // Keep ActivityKit requests inside the LiveActivityIntent execution window.
        await reconcileTask?.value
        return accepted
    }

    private func receive(_ json: String) {
        guard let data = json.data(using: .utf8),
              let snapshot = try? JSONDecoder().decode(SurfaceSnapshot.self, from: data), snapshot.schemaVersion == 1 else { return }
        latest = snapshot
        _ = SurfaceSnapshotStore.write(json)
        // Session timer ticks do not consume WidgetKit's reload budget. Card/account/date changes do.
        let fingerprint = WidgetFingerprint(snapshot: snapshot)
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        let encoded = try? encoder.encode(fingerprint)
        let expiryShortened = snapshot.validUntilMs < lastWidgetExpiryMs
        let expiryRenewed = snapshot.validUntilMs - lastWidgetExpiryMs >= 30 * 60 * 1000
        if encoded != lastWidgetContent || expiryShortened || expiryRenewed {
            lastWidgetContent = encoded
            lastWidgetExpiryMs = snapshot.validUntilMs
            WidgetCenter.shared.reloadAllTimelines()
            let schedule = PrayerSchedule(language: snapshot.language, zone: TimeZone.current.identifier,
                                          slots: snapshot.isUsable() ? snapshot.prayerSchedule ?? [] : [])
            WatchPublisher.shared.publish(schedule, summaries: WatchSummaries(snapshot))
        }
        if reconcileTask == nil {
            reconcileTask = _Concurrency.Task { [weak self] in
                guard let self else { return }
                while let current = self.latest {
                    self.latest = nil
                    await self.reconcile(current)
                }
                self.reconcileTask = nil
            }
        }
    }

    private func reconcile(_ snapshot: SurfaceSnapshot) async {
        let now = Date()
        let usable = snapshot.isUsable(at: now)
        let desired = usable ? snapshot.sessions.filter {
            $0.status != "completed" && $0.expiryDate > now
        } : []
        let existing = Activity<SurfaceActivityAttributes>.activities
        for activity in existing {
            guard activity.attributes.userID == snapshot.userId,
                  let session = desired.first(where: { $0.id == activity.attributes.sessionID }) else {
                await activity.end(nil, dismissalPolicy: .immediate)
                continue
            }
            let state = SurfaceActivityAttributes.ContentState(session: session.activityPresentation, language: snapshot.language)
            let updated = content(for: state, validUntilMs: snapshot.validUntilMs)
            let oldStaleDate = activity.content.staleDate ?? .distantPast
            let staleDateChanged = updated.staleDate.map { $0 < oldStaleDate || $0.timeIntervalSince(oldStaleDate) >= 30 * 60 } ?? false
            if activity.content.state != state || staleDateChanged {
                await activity.update(updated)
            }
        }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        for session in desired where !existing.contains(where: { $0.attributes.sessionID == session.id && $0.attributes.userID == snapshot.userId }) {
            let state = SurfaceActivityAttributes.ContentState(session: session.activityPresentation, language: snapshot.language)
            // ActivityKit can refuse background starts or the system activity limit. The in-app session
            // keeps running; foreground refresh retries from the same source state without duplication.
            _ = try? Activity.request(
                attributes: SurfaceActivityAttributes(sessionID: session.id, userID: snapshot.userId),
                content: content(for: state, validUntilMs: snapshot.validUntilMs), pushType: nil
            )
        }
    }

    private func content(for state: SurfaceActivityAttributes.ContentState, validUntilMs: Int64) -> ActivityContent<SurfaceActivityAttributes.ContentState> {
        let limit = min(state.session.expiryDate, Date(timeIntervalSince1970: Double(validUntilMs) / 1000))
        let stale = state.session.status == "running" ? min(state.session.endDate ?? limit, limit) : limit
        return ActivityContent(state: state, staleDate: stale)
    }
}

private struct WidgetFingerprint: Encodable {
    let userID: String
    let date: String
    let language: String
    let signedIn: Bool
    let cards: [SurfaceCard]
    let prayerSchedule: [SurfacePrayerSlot]?
    init(snapshot: SurfaceSnapshot) {
        userID = snapshot.userId; date = snapshot.localDate; language = snapshot.language
        signedIn = snapshot.signedIn; cards = snapshot.cards
        prayerSchedule = snapshot.prayerSchedule
    }
}
