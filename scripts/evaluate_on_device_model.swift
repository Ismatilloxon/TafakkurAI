import Foundation

/// Compile with the app's three inference source files and the pinned macOS llama.framework.
/// Run only with explicit, non-private evaluation prompts; this tool intentionally prints the answer.
@main
enum OnDeviceModelEvaluator {
    static func main() throws {
        let arguments = CommandLine.arguments
        guard arguments.count == 6 || arguments.count == 7 else {
            print("Usage: evaluator MODEL_DIRECTORY MODEL_ID SYSTEM_PROMPT_FILE USER_PROMPT_FILE MAX_TOKENS [ACTION_SCHEMA_FILE]")
            throw LlamaInferenceFailure.failed
        }
        let package = try LocalGGUFModelPackage(directory: URL(fileURLWithPath: arguments[1]))
        guard let model = package.models.first(where: { $0.modelId == arguments[2] }) else {
            throw LlamaInferenceFailure.invalidModel
        }
        let cancellation = NativeInferenceCancellation()
        let file = try package.verify(model, isCancelled: { cancellation.isCancelled })
        let request = NativeModelGenerationRequest(
            systemPrompt: try String(contentsOfFile: arguments[3], encoding: .utf8),
            userPrompt: try String(contentsOfFile: arguments[4], encoding: .utf8),
            maxOutputTokens: Int(arguments[5]) ?? 384,
            actionSchemaJSON: arguments.count == 7 ? try String(contentsOfFile: arguments[6], encoding: .utf8) : nil
        )
        guard (1...768).contains(request.maxOutputTokens),
              request.systemPrompt.count + request.userPrompt.count <= 12_000 else { throw LlamaInferenceFailure.requestTooLarge }
        let start = Date()
        let runtime = try LocalLlamaRuntime(file: file, descriptor: model, cancellation: cancellation)
        var final = ""
        var snapshots = 0
        try runtime.generate(request: request, cancellation: cancellation) { final = $0; snapshots += 1 }
        print(final)
        print("model=\(model.modelId) snapshots=\(snapshots) seconds=\(String(format: "%.2f", Date().timeIntervalSince(start)))")
    }
}
