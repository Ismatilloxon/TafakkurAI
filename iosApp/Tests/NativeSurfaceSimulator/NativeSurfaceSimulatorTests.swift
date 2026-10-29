import XCTest

/// Exercises the installed production app; no fixtures or authentication bypasses are injected.
final class NativeSurfaceSimulatorTests: XCTestCase {
    @MainActor func testInstalledAppAccessibility() throws {
        let app = XCUIApplication(bundleIdentifier: "com.example.tafakkurai.TafakkurAI")
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
        let english = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "English,")).firstMatch
        if english.waitForExistence(timeout: 3) {
            english.tap()
            XCTAssertTrue(app.buttons["Continue"].waitForExistence(timeout: 5))
            app.buttons["Continue"].tap()
        }
        if app.buttons["Skip"].waitForExistence(timeout: 5) { app.buttons["Skip"].tap() }
        app.open(URL(string: "tafakkur://surface/focus")!)
        let start = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Start,")).firstMatch
        if start.waitForExistence(timeout: 5) { start.tap() }
        let pause = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Pause,")).firstMatch
        XCTAssertTrue(pause.waitForExistence(timeout: 5))
        pause.tap()
        let resume = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Resume,")).firstMatch
        XCTAssertTrue(resume.waitForExistence(timeout: 5))
        resume.tap()
        XCTAssertTrue(pause.waitForExistence(timeout: 5))
        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = "Native surfaces initial state"
        screenshot.lifetime = .keepAlways
        add(screenshot)
        let tree = XCTAttachment(string: app.debugDescription)
        tree.name = "Accessibility tree"
        tree.lifetime = .keepAlways
        add(tree)
        print("NATIVE_SURFACES_ACCESSIBILITY\n\(app.debugDescription)")
        XCUIDevice.shared.press(.home)
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.01))
            .press(forDuration: 0.1, thenDragTo: springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.8)))
        let activityShot = XCTAttachment(screenshot: springboard.screenshot())
        activityShot.name = "Live Activity system surface"
        activityShot.lifetime = .keepAlways
        add(activityShot)
        print("NATIVE_SURFACES_SPRINGBOARD\n\(springboard.debugDescription)")
    }
}
