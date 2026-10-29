import ActivityKit
import Foundation

struct SurfaceActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        let session: SurfaceSession
        let language: String
    }
    let sessionID: String
    let userID: String
}
