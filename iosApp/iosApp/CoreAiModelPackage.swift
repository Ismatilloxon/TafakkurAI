import CryptoKit
import Foundation
import _Concurrency

/// Integrity and scope checks for an app-bundled, licensed model and its embedded tokenizer.
struct CoreAiModelPackage {
    let directory: URL
    let minimumDeviceMemoryBytes: UInt64
    private let descriptor: Descriptor

    init(bundle: Bundle) throws {
        guard let folder = bundle.url(forResource: "TafakkurLanguageModel", withExtension: nil) else {
            throw PackageFailure.missing
        }
        let manifest = folder.appendingPathComponent("tafakkur-model.json")
        let size = try manifest.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
        guard (1...65_536).contains(size) else { throw PackageFailure.invalid }
        let descriptor = try JSONDecoder().decode(Descriptor.self, from: Data(contentsOf: manifest))
        guard descriptor.formatVersion == 1,
              !descriptor.modelId.isEmpty, !descriptor.license.isEmpty,
              !descriptor.languages.isEmpty,
              descriptor.minimumDeviceMemoryBytes >= 4_294_967_296,
              descriptor.files.keys.contains(where: { $0.hasSuffix(".aimodel") }),
              descriptor.files["tokenizer/tokenizer.json"] != nil,
              descriptor.files["tokenizer/tokenizer_config.json"] != nil else { throw PackageFailure.invalid }
        self.directory = folder
        self.descriptor = descriptor
        self.minimumDeviceMemoryBytes = descriptor.minimumDeviceMemoryBytes
    }

    func supports(languageTag: String) -> Bool {
        let requested = languageTag.lowercased().replacingOccurrences(of: "_", with: "-")
        return descriptor.languages.contains { tag in
            let supported = tag.lowercased().replacingOccurrences(of: "_", with: "-")
            return !supported.isEmpty && (requested == supported || requested.hasPrefix(supported + "-"))
        }
    }

    func verifyFiles() throws {
        let files = FileManager.default
        let root = directory.resolvingSymlinksInPath().standardizedFileURL.path + "/"
        var total = 0
        var actualPaths = Set<String>()
        var enumerationFailed = false
        guard let contents = files.enumerator(
            at: directory,
            includingPropertiesForKeys: [.isRegularFileKey, .isSymbolicLinkKey, .fileSizeKey],
            errorHandler: { _, _ in enumerationFailed = true; return false }
        ) else { throw PackageFailure.invalid }
        for case let url as URL in contents {
            try _Concurrency.Task.checkCancellation()
            let attributes = try url.resourceValues(forKeys: [.isRegularFileKey, .isSymbolicLinkKey, .fileSizeKey])
            guard attributes.isSymbolicLink != true else { throw PackageFailure.invalid }
            guard attributes.isRegularFile == true else { continue }
            let path = url.standardizedFileURL.path
            guard path.hasPrefix(root) else { throw PackageFailure.invalid }
            let relative = String(path.dropFirst(root.count))
            if relative == "tafakkur-model.json" { continue }
            actualPaths.insert(relative)
            total += attributes.fileSize ?? 0
            guard total <= 2_147_483_648 else { throw PackageFailure.invalid }
        }
        guard !enumerationFailed, actualPaths == Set(descriptor.files.keys) else { throw PackageFailure.invalid }
        for (relative, expectedHash) in descriptor.files {
            let components = relative.split(separator: "/")
            guard !relative.hasPrefix("/"), !components.contains(".."), !components.contains("."),
                  expectedHash.range(of: "^[a-f0-9]{64}$", options: .regularExpression) != nil else { throw PackageFailure.invalid }
            let handle = try FileHandle(forReadingFrom: directory.appendingPathComponent(relative))
            defer { try? handle.close() }
            var hash = SHA256()
            while let bytes = try handle.read(upToCount: 65_536), !bytes.isEmpty {
                try _Concurrency.Task.checkCancellation()
                hash.update(data: bytes)
            }
            let actualHash = hash.finalize().map { String(format: "%02x", $0) }.joined()
            guard actualHash == expectedHash else { throw PackageFailure.invalid }
        }
        // Require a role-aware template. The upstream wrapper otherwise falls back to
        // concatenating messages after a template error, losing instruction boundaries.
        let configuration = directory.appendingPathComponent("tokenizer/tokenizer_config.json")
        let size = try configuration.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
        guard (1...1_048_576).contains(size),
              let object = try JSONSerialization.jsonObject(with: Data(contentsOf: configuration)) as? [String: Any],
              let template = object["chat_template"] as? String,
              !template.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { throw PackageFailure.invalid }
    }

    private struct Descriptor: Decodable {
        let formatVersion: Int
        let modelId: String
        let license: String
        let languages: [String]
        let minimumDeviceMemoryBytes: UInt64
        let files: [String: String]
    }

    private enum PackageFailure: Error { case missing, invalid }
}
