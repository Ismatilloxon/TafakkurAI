import Foundation

/// A disposable projection, never a second database. Protected files are unavailable while locked.
enum SurfaceSnapshotStore {
    static let appGroup = "group.com.example.tafakkurai.TafakkurAI"
    private static var directory: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup)
    }
    private static var snapshotURL: URL? { directory?.appendingPathComponent("surface-snapshot-v1.json") }

    static func read() -> SurfaceSnapshot? {
        guard let url = snapshotURL, let data = try? Data(contentsOf: url), data.count < 1_000_000,
              let value = try? JSONDecoder().decode(SurfaceSnapshot.self, from: data), value.schemaVersion == 1 else { return nil }
        return value
    }

    @discardableResult static func write(_ json: String) -> SurfaceSnapshot? {
        guard let data = json.data(using: .utf8), data.count < 1_000_000,
              let value = try? JSONDecoder().decode(SurfaceSnapshot.self, from: data), value.schemaVersion == 1 else { return nil }
        guard let url = snapshotURL else { return nil }
        do {
            // A signed-out snapshot deliberately replaces the complete prior account snapshot.
            try data.write(to: url, options: [.atomic, .completeFileProtection])
            var protectedURL = url
            var resourceValues = URLResourceValues()
            resourceValues.isExcludedFromBackup = true
            try protectedURL.setResourceValues(resourceValues)
            return value
        } catch { return nil }
    }
}
