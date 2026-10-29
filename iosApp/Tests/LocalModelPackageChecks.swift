import CryptoKit
import Foundation

/// Small native checks, compiled directly with LocalGGUFModelPackage and NativeActionSchema.
@main
enum LocalModelPackageChecks {
    static func main() throws {
        let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
            .appendingPathComponent(".build/ai-provider/package-checks")
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: root) }
        let weights = Data(repeating: 7, count: 1_000_000)
        let modelFile = root.appendingPathComponent("test.gguf")
        try weights.write(to: modelFile)
        let digest = SHA256.hash(data: weights).map { String(format: "%02x", $0) }.joined()
        let model: [String: Any] = [
            "modelId": "test", "fileName": "test.gguf", "sha256": digest,
            "fileSizeBytes": weights.count, "license": "Apache-2.0", "languages": ["uz", "en", "ru"],
            "minimumDeviceMemoryBytes": 4_294_967_296 as UInt64,
            "minimumAvailableMemoryBytes": 1_610_612_736 as UInt64,
            "contextTokens": 2048, "qualityRank": 200, "chatTemplate": "qwen3.5-chatml-no-thinking",
        ]
        func writeManifest(_ entry: [String: Any]) throws {
            try JSONSerialization.data(withJSONObject: ["formatVersion": 1, "models": [entry]])
                .write(to: root.appendingPathComponent("tafakkur-models.json"))
        }
        func rejects(_ operation: () throws -> Void) throws {
            do { try operation() } catch { return }
            throw CheckFailure.unexpectedAcceptance
        }
        var checks = 0
        try writeManifest(model)
        let package = try LocalGGUFModelPackage(directory: root)
        let descriptor = package.models[0]
        guard descriptor.supports(languageTag: "uz-Latn"), descriptor.supports(languageTag: "uz_Cyrl"),
              !descriptor.supports(languageTag: "ja") else { throw CheckFailure.invalidLocale }
        checks += 1
        _ = try package.verify(descriptor, isCancelled: { false }); checks += 1
        try rejects { _ = try package.verify(descriptor, isCancelled: { true }) }; checks += 1
        try Data(repeating: 8, count: weights.count).write(to: modelFile)
        try rejects { _ = try package.verify(descriptor, isCancelled: { false }) }; checks += 1
        var changed = model
        changed["fileName"] = "../test.gguf"
        try writeManifest(changed)
        try rejects { _ = try LocalGGUFModelPackage(directory: root) }; checks += 1
        changed = model; changed["sha256"] = "unchecked"
        try writeManifest(changed)
        try rejects { _ = try LocalGGUFModelPackage(directory: root) }; checks += 1
        changed = model; changed["chatTemplate"] = "download-from-network"
        try writeManifest(changed)
        try rejects { _ = try LocalGGUFModelPackage(directory: root) }; checks += 1
        try writeManifest(model)
        try FileManager.default.removeItem(at: modelFile)
        try FileManager.default.createSymbolicLink(at: modelFile, withDestinationURL: root.appendingPathComponent("tafakkur-models.json"))
        try rejects { _ = try package.fileURL(for: descriptor) }; checks += 1
        let schema = #"{"type":"object","additionalProperties":false,"required":["intent"],"properties":{"intent":{"enum":["none","clarify"]}}}"#
        let grammar = try NativeActionSchema.grammar(json: schema)
        guard grammar.contains("root ::="), grammar.contains("none"), grammar.contains("clarify"),
              !grammar.contains("any-network-call") else { throw CheckFailure.invalidGrammar }
        checks += 1
        try rejects { _ = try NativeActionSchema.grammar(json: #"{"type":"object","additionalProperties":true}"#) }; checks += 1
        #if canImport(FoundationModels)
        if #available(macOS 26.0, *) {
            _ = try NativeActionSchema.foundation(json: schema)
            checks += 1
        }
        #endif
        if CommandLine.arguments.count == 2 {
            // The test input is extracted verbatim from the shared production schema by the caller.
            let full = try String(contentsOfFile: CommandLine.arguments[1], encoding: .utf8)
            let fullGrammar = try NativeActionSchema.grammar(json: full)
            let actions = ["create_task", "log_activity", "create_habit", "save_gratitude", "start_hifz", "create_flashcards"]
            guard actions.allSatisfy({ fullGrammar.contains($0) }) else { throw CheckFailure.invalidGrammar }
            checks += 1
            #if canImport(FoundationModels)
            if #available(macOS 26.0, *) {
                _ = try NativeActionSchema.foundation(json: full)
                checks += 1
            }
            #endif
        }
        print("PASS \(checks) native package/schema checks")
    }

    private enum CheckFailure: Error { case unexpectedAcceptance, invalidLocale, invalidGrammar }
}
