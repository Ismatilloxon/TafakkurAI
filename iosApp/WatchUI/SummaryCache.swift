import Foundation

/// Personal summaries need stronger protection than public prayer times.
enum SummaryCache {
    private static var file: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: "group.com.example.tafakkurai.TafakkurAI")?
            .appendingPathComponent("watch-summaries-v1.json")
    }

    static func read() -> WatchSummaries? {
        guard let file, let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode(WatchSummaries.self, from: data)
    }

    static func clear() {
        if let file { try? FileManager.default.removeItem(at: file) }
    }

    static func save(_ summaries: WatchSummaries) throws {
        guard let file else { throw CocoaError(.fileNoSuchFile) }
        try JSONEncoder().encode(summaries).write(to: file, options: [.atomic, .completeFileProtection])
        var url = file
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? url.setResourceValues(values)
    }
}
