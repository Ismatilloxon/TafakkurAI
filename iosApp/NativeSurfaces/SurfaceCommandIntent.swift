import AppIntents
import Foundation

/// LiveActivityIntent is executed in the containing app, where Koin and the source database live.
/// Both targets declare the same type so WidgetKit can pass its serialized parameters to the app.
struct SurfaceCommandIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = .init("surface.action", table: "NativeSurfaces")
    static var authenticationPolicy: IntentAuthenticationPolicy { .requiresAuthentication }
    static var openAppWhenRun = false
    static var isDiscoverable = false

    @Parameter(title: .init("surface.command", table: "NativeSurfaces")) var command: String

    init() {}
    init(command: String) { self.command = command }

    @MainActor func perform() async throws -> some IntentResult {
        guard await performInApp() else { throw SurfaceCommandError.rejected }
        return .result()
    }

    @MainActor private func performInApp() async -> Bool {
        #if !WIDGET_EXTENSION
        return await NativeSurfaceCoordinator.shared.perform(command)
        #else
        // The app supplies the implementation; this branch is never a fallback writer.
        return false
        #endif
    }
}

enum SurfaceCommandError: Error, LocalizedError {
    case rejected
    var errorDescription: String? { SurfaceText.text("surface.command_failed") }
}
