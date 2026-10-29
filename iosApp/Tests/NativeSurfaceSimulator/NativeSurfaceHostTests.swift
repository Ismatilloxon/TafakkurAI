import ActivityKit
import XCTest
import Shared
@testable import TafakkurAI

/// Runs in the installed app process against the QA Simulator's source database.
final class NativeSurfaceHostTests: XCTestCase {
    @MainActor private func snapshot() throws -> TafakkurAI.SurfaceSnapshot {
        NativeSurfaceCoordinator.shared.refresh()
        return try JSONDecoder().decode(TafakkurAI.SurfaceSnapshot.self, from: Data(NativeSurfaceBridge.shared.snapshotJson().utf8))
    }

    @MainActor func testIntentFocusLifecycleAndSharedCache() async throws {
        let before = try snapshot()
        XCTAssertTrue(before.signedIn, "Complete the app's local onboarding before running this test.")
        let start: [String: String] = ["id": UUID().uuidString, "userId": before.userId,
            "localDate": before.localDate, "name": "focus_start", "entityId": "", "value": ""]
        let startJSON = String(decoding: try JSONSerialization.data(withJSONObject: start), as: UTF8.self)
        _ = try await SurfaceCommandIntent(command: startJSON).perform()
        let running = try XCTUnwrap(try snapshot().sessions.first { $0.kind == "focus" && $0.status == "running" })
        XCTAssertTrue(running.endDate! > Date())
        try XCTSkipUnless(ActivityAuthorizationInfo().areActivitiesEnabled,
            "Live Activities are disabled in this Simulator; the in-app focus lifecycle remains covered.")
        let nativeActivity = try XCTUnwrap(Activity<SurfaceActivityAttributes>.activities.first { $0.attributes.sessionID == running.id },
            "The real app intent must create an ActivityKit activity, not only a shared session.")
        XCTAssertEqual(nativeActivity.attributes.userID, before.userId)
        XCTAssertEqual(nativeActivity.content.state.session.status, "running")
        let pause = try XCTUnwrap(running.actions.first { $0.symbol == "pause" })
        _ = try await SurfaceCommandIntent(command: pause.command).perform()
        let paused = try XCTUnwrap(try snapshot().sessions.first { $0.id == running.id })
        XCTAssertEqual(paused.status, "paused")
        XCTAssertEqual(nativeActivity.content.state.session.status, "paused")
        // Replayed platform deliveries must remain idempotent.
        _ = try await SurfaceCommandIntent(command: pause.command).perform()
        XCTAssertEqual(try snapshot().sessions.first { $0.id == running.id }?.status, "paused")
        let resume = try XCTUnwrap(paused.actions.first { $0.symbol == "play" })
        _ = try await SurfaceCommandIntent(command: resume.command).perform()
        let resumed = try XCTUnwrap(try snapshot().sessions.first { $0.id == running.id })
        XCTAssertEqual(resumed.status, "running")
        XCTAssertEqual(nativeActivity.content.state.session.status, "running")
        let cached = try XCTUnwrap(SurfaceSnapshotStore.read())
        XCTAssertEqual(cached.sessions.first { $0.id == running.id }?.status, "running")
        print("NATIVE_SURFACE_ACTIVE_ACTIVITIES \(Activity<SurfaceActivityAttributes>.activities.count)")
        let end = try XCTUnwrap(resumed.actions.first { $0.symbol == "stop" })
        _ = try await SurfaceCommandIntent(command: end.command).perform()
        XCTAssertFalse(try snapshot().sessions.contains { $0.id == running.id && $0.status == "running" })
        XCTAssertFalse(Activity<SurfaceActivityAttributes>.activities.contains { $0.attributes.sessionID == running.id })
    }

    @MainActor func testNativeSnapshotContainsAllTenSourceCards() throws {
        let current = try snapshot()
        XCTAssertTrue(current.signedIn)
        XCTAssertTrue(current.isUsable())
        XCTAssertEqual(Set(current.cards.map(\.kind)), Set(SurfaceKind.allCases.map(\.rawValue)))
        XCTAssertEqual(current.cards.count, 10)
        XCTAssertEqual(current.cards.first { $0.kind == "balance" }?.items.count, 6)
        let cached = try XCTUnwrap(SurfaceSnapshotStore.read(), "The real App Group container must be available to the containing app.")
        XCTAssertEqual(cached.userId, current.userId)
        XCTAssertEqual(cached.localDate, current.localDate)
        XCTAssertEqual(Set(cached.cards.map(\.kind)), Set(current.cards.map(\.kind)))
    }

    @MainActor func testNativeIntentRejectsWrongAccount() async throws {
        let current = try snapshot()
        let forged: [String: String] = ["id": UUID().uuidString, "userId": "different-account",
            "localDate": current.localDate, "name": "focus_start", "entityId": "", "value": ""]
        let json = String(decoding: try JSONSerialization.data(withJSONObject: forged), as: UTF8.self)
        let before = current.sessions
        do {
            _ = try await SurfaceCommandIntent(command: json).perform()
            XCTFail("Cross-account App Intent must fail before source mutation.")
        } catch {
            XCTAssertTrue(error is SurfaceCommandError)
        }
        XCTAssertEqual(Dictionary(uniqueKeysWithValues: try snapshot().sessions.map { ($0.id, $0.status) }),
                       Dictionary(uniqueKeysWithValues: before.map { ($0.id, $0.status) }))
    }
}
