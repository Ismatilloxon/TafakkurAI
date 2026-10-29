import Foundation
import Shared
import _Concurrency

// CoreAI ships with SDK 27. The separate CoreAILM product supplies CoreAILanguageModels.
// No fake implementation or remotely downloaded tokenizer is used when either module is absent.
#if canImport(CoreAI) && canImport(CoreAILanguageModels) && canImport(FoundationModels)
import CoreAI
import CoreAILanguageModels
import FoundationModels
#endif

enum CoreAiModelProvider {
    static func makeIfSupported() -> IosLanguageModelBridge? {
        #if canImport(CoreAI) && canImport(CoreAILanguageModels) && canImport(FoundationModels)
        if #available(iOS 27.0, *) { return CoreAiLanguageModel() }
        #endif
        return nil
    }
}

#if canImport(CoreAI) && canImport(CoreAILanguageModels) && canImport(FoundationModels)
@available(iOS 27.0, *)
private final class CoreAiLanguageModel: IosLanguageModelBridge {
    private let resources: CoreAiModelPackage?
    private let resourceFailure: OnDeviceModelStatus

    init() {
        resources = try? CoreAiModelPackage(bundle: .main)
        resourceFailure = Bundle.main.url(forResource: "TafakkurLanguageModel", withExtension: nil) == nil ? .modelMissing : .modelInvalid
    }

    func availability(languageTag: String) -> OnDeviceModelStatus {
        guard let resources else { return resourceFailure }
        guard resources.supports(languageTag: languageTag) else { return .languageUnsupported }
        guard ProcessInfo.processInfo.physicalMemory >= resources.minimumDeviceMemoryBytes else { return .deviceUnsupported }
        guard ProcessInfo.processInfo.thermalState != .critical else { return .modelNotReady }
        do {
            let bundle = try LanguageBundle(at: resources.directory)
            // Apple's package otherwise falls back to downloading a tokenizer from Hugging Face.
            guard bundle.hasEmbeddedTokenizer,
                  bundle.maxContextLength > 768,
                  bundle.maxContextLength <= 4096 else { return .modelInvalid }
            return .ready
        } catch {
            return .modelInvalid
        }
    }

    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        let cancellation = AppleGenerationCancellation()
        let status = availability(languageTag: request.languageTag)
        guard status == .ready, let resources else {
            observer.onFailure(reason: status)
            return cancellation
        }
        // The KMP adapter serializes requests. Loading and checksumming run off the main actor.
        let task = _Concurrency.Task {
            do {
                try _Concurrency.Task.checkCancellation()
                try resources.verifyFiles()
                // Exact public API in apple/coreai-models 0.2.0; .auto grows KV storage as needed.
                let model = try await CoreAILanguageModel(resourcesAt: resources.directory, kvCacheStrategy: .auto)
                try _Concurrency.Task.checkCancellation()
                let session = LanguageModelSession(model: model, instructions: request.systemPrompt)
                let options = GenerationOptions(sampling: .greedy, maximumResponseTokens: Int(request.maxOutputTokens))
                if request.responseFormat == .actionJson {
                    let schema = try NativeActionSchema.foundation(json: (request.responseSchemaJson ?? OnDeviceActionSchema.shared.json))
                    for try await response in session.streamResponse(to: request.userPrompt, schema: schema, options: options) {
                        try _Concurrency.Task.checkCancellation()
                        let content = response.content.jsonString
                        await MainActor.run { observer.onSnapshot(value: content) }
                    }
                } else {
                    for try await response in session.streamResponse(to: request.userPrompt, options: options) {
                        try _Concurrency.Task.checkCancellation()
                        let content = response.content
                        await MainActor.run { observer.onSnapshot(value: content) }
                    }
                }
                try _Concurrency.Task.checkCancellation()
                await MainActor.run { observer.onComplete() }
            } catch is CancellationError {
                // No partial answer is committed by a cancelled Kotlin collector.
            } catch {
                guard !_Concurrency.Task.isCancelled else { return }
                await MainActor.run { observer.onFailure(reason: .failed) }
            }
            // Cancelling stops observer delivery. CoreAILM 0.2.0's independent pipelined
            // producer may retain its KV state and finish the bounded token request.
        }
        cancellation.attach(task)
        return cancellation
    }
}
#endif
