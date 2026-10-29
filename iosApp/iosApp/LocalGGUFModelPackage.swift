import CryptoKit
import Foundation

/// Reviewed model metadata. It does not download files or execute model-provided code.
struct LocalGGUFModelPackage {
    struct Model: Decodable {
        let modelId: String
        let fileName: String
        let sha256: String
        let fileSizeBytes: UInt64
        let license: String
        let languages: [String]
        let minimumDeviceMemoryBytes: UInt64
        let minimumAvailableMemoryBytes: UInt64
        let contextTokens: Int
        let qualityRank: Int
        let chatTemplate: String

        func supports(languageTag: String) -> Bool {
            let tag = languageTag.lowercased().replacingOccurrences(of: "_", with: "-")
            return languages.contains {
                let language = $0.lowercased().replacingOccurrences(of: "_", with: "-")
                return tag == language || tag.hasPrefix(language + "-")
            }
        }
    }

    enum Failure: Error { case missing, invalid, cancelled }
    let directory: URL
    let models: [Model]

    init(directory: URL?) throws {
        guard let directory else { throw Failure.missing }
        self.directory = directory
        let values = try directory.resourceValues(forKeys: [.isDirectoryKey, .isSymbolicLinkKey])
        guard values.isDirectory == true, values.isSymbolicLink != true else { throw Failure.invalid }
        let manifest = directory.appendingPathComponent("tafakkur-models.json")
        let manifestValues = try manifest.resourceValues(forKeys: [.fileSizeKey, .isSymbolicLinkKey])
        guard manifestValues.isSymbolicLink != true,
              (1...65_536).contains(manifestValues.fileSize ?? 0) else { throw Failure.invalid }
        let descriptor = try JSONDecoder().decode(Descriptor.self, from: Data(contentsOf: manifest))
        guard descriptor.formatVersion == 1, (1...4).contains(descriptor.models.count),
              Set(descriptor.models.map(\.modelId)).count == descriptor.models.count,
              Set(descriptor.models.map(\.fileName)).count == descriptor.models.count else { throw Failure.invalid }
        for model in descriptor.models {
            guard !model.modelId.isEmpty, model.modelId.count <= 128,
                  model.fileName.range(of: "^[A-Za-z0-9._-]+\\.gguf$", options: .regularExpression) != nil,
                  !model.fileName.contains(".."),
                  model.sha256.range(of: "^[a-f0-9]{64}$", options: .regularExpression) != nil,
                  (1_000_000...4_294_967_295).contains(model.fileSizeBytes),
                  !model.license.isEmpty, !model.languages.isEmpty,
                  model.languages.allSatisfy({ $0.range(of: "^[A-Za-z]{2,3}(-[A-Za-z]{2,8})*$", options: .regularExpression) != nil }),
                  model.minimumDeviceMemoryBytes >= 4_294_967_296,
                  model.minimumAvailableMemoryBytes >= model.fileSizeBytes + 536_870_912,
                  (1024...4096).contains(model.contextTokens),
                  (1...1000).contains(model.qualityRank),
                  model.chatTemplate == "qwen3.5-chatml-no-thinking" else { throw Failure.invalid }
        }
        self.models = descriptor.models.sorted { $0.qualityRank > $1.qualityRank }
    }

    func fileURL(for model: Model) throws -> URL {
        let file = directory.appendingPathComponent(model.fileName)
        guard FileManager.default.fileExists(atPath: file.path) else { throw Failure.missing }
        let values = try file.resourceValues(forKeys: [.isSymbolicLinkKey, .isRegularFileKey, .fileSizeKey])
        guard values.isRegularFile == true, values.isSymbolicLink != true,
              UInt64(values.fileSize ?? 0) == model.fileSizeBytes,
              file.resolvingSymlinksInPath().deletingLastPathComponent().standardizedFileURL.path
                == directory.resolvingSymlinksInPath().standardizedFileURL.path else { throw Failure.invalid }
        return file
    }

    func verify(_ model: Model, isCancelled: () -> Bool) throws -> URL {
        let file = try fileURL(for: model)
        let handle = try FileHandle(forReadingFrom: file)
        defer { try? handle.close() }
        var hash = SHA256()
        var total: UInt64 = 0
        while let bytes = try handle.read(upToCount: 1_048_576), !bytes.isEmpty {
            guard !isCancelled() else { throw Failure.cancelled }
            total += UInt64(bytes.count)
            guard total <= model.fileSizeBytes else { throw Failure.invalid }
            hash.update(data: bytes)
        }
        let digest = hash.finalize().map { String(format: "%02x", $0) }.joined()
        guard total == model.fileSizeBytes, digest == model.sha256 else { throw Failure.invalid }
        // A replacement after admission must not turn into a different model file.
        _ = try fileURL(for: model)
        return file
    }

    private struct Descriptor: Decodable { let formatVersion: Int; let models: [Model] }
}
