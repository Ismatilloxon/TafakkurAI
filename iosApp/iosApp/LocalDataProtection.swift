import Foundation

/// Applied before SQLiter opens the database. This is file protection, not SQLCipher encryption.
enum LocalDataProtection {
    static func configure() -> Bool {
        let files = FileManager.default
        do {
            for location in [FileManager.SearchPathDirectory.documentDirectory, .applicationSupportDirectory] {
                var directory = try files.url(for: location, in: .userDomainMask, appropriateFor: nil, create: true)
                var values = URLResourceValues()
                values.isExcludedFromBackup = true
                try directory.setResourceValues(values)
                try protect(directory, files: files)

                // Update existing database/WAL files too; directory attributes govern new files.
                var enumerationFailed = false
                guard let children = files.enumerator(
                    at: directory,
                    includingPropertiesForKeys: [.isSymbolicLinkKey],
                    options: [],
                    errorHandler: { _, _ in enumerationFailed = true; return false }
                ) else { return false }
                for case let child as URL in children {
                    if try child.resourceValues(forKeys: [.isSymbolicLinkKey]).isSymbolicLink == true {
                        children.skipDescendants()
                        continue
                    }
                    try protect(child, files: files)
                }
                if enumerationFailed { return false }
            }
            return true
        } catch {
            // No paths or private file metadata are logged. The native host offers a retry.
            return false
        }
    }

    private static func protect(_ url: URL, files: FileManager) throws {
        try files.setAttributes(
            [.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication],
            ofItemAtPath: url.path
        )
    }
}
