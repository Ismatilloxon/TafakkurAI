import Foundation
import Shared
import _Concurrency
#if canImport(FoundationModels)
import FoundationModels
#endif

/// Uses only Apple's on-device model. There is no network or Private Cloud Compute path.
final class AppleOnDeviceLanguageModel: IosLanguageModelBridge {
    func availability(languageTag: String) -> OnDeviceModelStatus {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *) {
            let model = SystemLanguageModel.default
            switch model.availability {
            case .unavailable(.deviceNotEligible):
                return .deviceUnsupported
            case .unavailable:
                return .modelNotReady
            case .available:
                // In particular, do not promise Uzbek support or silently switch to English.
                return model.supportsLocale(Locale(identifier: languageTag)) ? .ready : .languageUnsupported
            }
        }
        #endif
        return .deviceUnsupported
    }

    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        let cancellation = AppleGenerationCancellation()
        let status = availability(languageTag: request.languageTag)
        guard status == .ready else {
            observer.onFailure(reason: status)
            return cancellation
        }
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *) {
            let task = _Concurrency.Task { @MainActor in
                do {
                    try _Concurrency.Task.checkCancellation()
                    // Start fresh: the app selects a bounded, current local context for each turn.
                    let session = LanguageModelSession(
                        model: SystemLanguageModel.default,
                        instructions: request.systemPrompt
                    )
                    let options = GenerationOptions(
                        sampling: .greedy,
                        maximumResponseTokens: Int(request.maxOutputTokens)
                    )
                    if request.responseFormat == .actionJson {
                        let schema = try NativeActionSchema.foundation(json: (request.responseSchemaJson ?? OnDeviceActionSchema.shared.json))
                        for try await response in session.streamResponse(to: request.userPrompt, schema: schema, options: options) {
                            try _Concurrency.Task.checkCancellation()
                            observer.onSnapshot(value: response.content.jsonString)
                        }
                    } else {
                        for try await response in session.streamResponse(to: request.userPrompt, options: options) {
                            try _Concurrency.Task.checkCancellation()
                            observer.onSnapshot(value: response.content)
                        }
                    }
                    try _Concurrency.Task.checkCancellation()
                    observer.onComplete()
                } catch is CancellationError {
                    // Kotlin's cancelled flow already owns completion; never persist partial output.
                } catch let error as LanguageModelSession.GenerationError {
                    guard !_Concurrency.Task.isCancelled else { return }
                    switch error {
                    case .unsupportedLanguageOrLocale:
                        observer.onFailure(reason: .languageUnsupported)
                    case .exceededContextWindowSize:
                        observer.onFailure(reason: .requestTooLarge)
                    case .assetsUnavailable, .rateLimited, .concurrentRequests:
                        observer.onFailure(reason: .modelNotReady)
                    default:
                        observer.onFailure(reason: .failed)
                    }
                } catch {
                    guard !_Concurrency.Task.isCancelled else { return }
                    // Native errors can include prompt excerpts. Never log or return them.
                    observer.onFailure(reason: .failed)
                }
            }
            cancellation.attach(task)
            return cancellation
        }
        #endif
        observer.onFailure(reason: .deviceUnsupported)
        return cancellation
    }
}

final class AppleGenerationCancellation: IosGenerationCancellation {
    private let lock = NSLock()
    private var task: _Concurrency.Task<Void, Never>?
    private var cancelled = false

    func attach(_ task: _Concurrency.Task<Void, Never>) {
        lock.lock()
        self.task = task
        let shouldCancel = cancelled
        lock.unlock()
        if shouldCancel { task.cancel() }
    }

    func cancel() {
        lock.lock()
        cancelled = true
        let activeTask = task
        task = nil
        lock.unlock()
        activeTask?.cancel()
    }
}
