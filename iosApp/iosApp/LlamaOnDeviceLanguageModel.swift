import Foundation
import Shared
import os
#if canImport(llama)
import llama
#endif

protocol LocalModelDeviceCapabilities {
    var physicalMemory: UInt64 { get }
    var availableMemory: UInt64 { get }
    var isThermallyConstrained: Bool { get }
}

struct IPhoneModelDeviceCapabilities: LocalModelDeviceCapabilities {
    var physicalMemory: UInt64 { ProcessInfo.processInfo.physicalMemory }
    var availableMemory: UInt64 { UInt64(os_proc_available_memory()) }
    var isThermallyConstrained: Bool {
        let state = ProcessInfo.processInfo.thermalState
        return state == .serious || state == .critical
    }
}

/// The model/runtime dependency is injected at the platform boundary; no network is involved.
final class LlamaOnDeviceLanguageModel: IosLanguageModelBridge {
    private let package: LocalGGUFModelPackage?
    private let packageFailure: OnDeviceModelStatus
    private let device: LocalModelDeviceCapabilities
    private let modelId: String?
    private static let inferenceQueue = DispatchQueue(label: "uz.tafakkur.ai.llama", qos: .userInitiated)
    #if canImport(llama)
    /// One cache for every provider: the queue is serial, so only one model is ever resident.
    private static let runtimeCache = LlamaRuntimeCache(queue: inferenceQueue)
    #endif

    init(directory: URL? = Bundle.main.url(forResource: "TafakkurGGUFModels", withExtension: nil),
         device: LocalModelDeviceCapabilities = IPhoneModelDeviceCapabilities(), modelId: String? = nil) {
        self.device = device
        self.modelId = modelId
        do {
            self.package = try LocalGGUFModelPackage(directory: directory)
            self.packageFailure = .modelInvalid
        } catch LocalGGUFModelPackage.Failure.missing {
            self.package = nil
            self.packageFailure = .modelMissing
        } catch {
            self.package = nil
            self.packageFailure = .modelInvalid
        }
    }

    static func productionProviders() -> [LlamaOnDeviceLanguageModel] {
        let directory = Bundle.main.url(forResource: "TafakkurGGUFModels", withExtension: nil)
        guard let package = try? LocalGGUFModelPackage(directory: directory) else {
            return [LlamaOnDeviceLanguageModel(directory: directory)]
        }
        // Each reviewed model is a separate candidate, so a corrupt 2B package cannot mask 0.8B.
        return package.models.map { LlamaOnDeviceLanguageModel(directory: directory, modelId: $0.modelId) }
    }

    /// A package rank is an explicit deployment policy, not a claim of measured language quality.
    func qualityRank(languageTag: String) -> Int {
        (try? admittedModel(languageTag: languageTag).qualityRank) ?? 0
    }

    func availability(languageTag: String) -> OnDeviceModelStatus {
        #if canImport(llama)
        do { _ = try admittedModel(languageTag: languageTag); return .ready }
        catch let error as LocalGenerationFailure { return error.status }
        catch { return .modelInvalid }
        #else
        return .modelNotReady
        #endif
    }

    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        let cancellation = NativeInferenceCancellation()
        let status = availability(languageTag: request.languageTag)
        guard status == .ready else {
            observer.onFailure(reason: status)
            return cancellation
        }
        #if canImport(llama)
        Self.inferenceQueue.async { [self] in
            do {
                try cancellation.check()
                guard (1...768).contains(Int(request.maxOutputTokens)),
                      request.systemPrompt.count + request.userPrompt.count <= 12_000,
                      !request.userPrompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
                    throw LocalGenerationFailure(status: .requestTooLarge)
                }
                let model = try admittedModel(languageTag: request.languageTag)
                guard let package else { throw LocalGenerationFailure(status: packageFailure) }
                let file: URL
                do { file = try package.verify(model, isCancelled: { cancellation.isCancelled }) }
                catch LocalGGUFModelPackage.Failure.cancelled { throw CancellationError() }
                catch { throw LocalGenerationFailure(status: .modelInvalid) }
                try cancellation.check()
                // Recheck actual process headroom after verification; admission can change while queued.
                guard device.availableMemory >= model.minimumAvailableMemoryBytes,
                      !device.isThermallyConstrained else { throw LocalGenerationFailure(status: .modelNotReady) }
                let runtime = try Self.runtimeCache.runtime(modelId: model.modelId) {
                    try LocalLlamaRuntime(file: file, descriptor: model, cancellation: cancellation)
                }
                defer { Self.runtimeCache.finish() }
                try runtime.generate(request: NativeModelGenerationRequest(systemPrompt: request.systemPrompt, userPrompt: request.userPrompt, maxOutputTokens: Int(request.maxOutputTokens), actionSchemaJSON: request.responseFormat == .actionJson ? (request.responseSchemaJson ?? OnDeviceActionSchema.shared.json) : nil), cancellation: cancellation) { value in
                    DispatchQueue.main.async {
                        guard !cancellation.isCancelled else { return }
                        observer.onSnapshot(value: value)
                    }
                }
                try cancellation.check()
                DispatchQueue.main.async {
                    guard !cancellation.isCancelled else { return }
                    observer.onComplete()
                }
                // The weights stay resident for the next turn; the conversation does not. Keys are
                // cleared before each generation, no prompt is written to disk, and the cache drops
                // the model on memory pressure, on backgrounding and when the user stops asking.
            } catch is CancellationError {
                // The cancelled Kotlin flow already owns termination.
            } catch {
                let reason = (error as? LocalGenerationFailure)?.status ?? (error as? LlamaInferenceFailure)?.status ?? .failed
                DispatchQueue.main.async {
                    guard !cancellation.isCancelled else { return }
                    observer.onFailure(reason: reason)
                }
            }
        }
        #endif
        return cancellation
    }

    private func admittedModel(languageTag: String) throws -> LocalGGUFModelPackage.Model {
        guard let package else { throw LocalGenerationFailure(status: packageFailure) }
        let candidates = package.models.filter {
            (modelId == nil || modelId == $0.modelId) && $0.supports(languageTag: languageTag)
        }
        guard !candidates.isEmpty else { throw LocalGenerationFailure(status: .languageUnsupported) }
        let fitting = candidates.filter { device.physicalMemory >= $0.minimumDeviceMemoryBytes }
        guard !fitting.isEmpty else { throw LocalGenerationFailure(status: .deviceUnsupported) }
        guard !device.isThermallyConstrained else { throw LocalGenerationFailure(status: .modelNotReady) }
        var failure: OnDeviceModelStatus = .modelMissing
        for model in fitting {
            do { _ = try package.fileURL(for: model) }
            catch LocalGGUFModelPackage.Failure.missing { continue }
            catch { failure = .modelInvalid; continue }
            guard device.availableMemory >= model.minimumAvailableMemoryBytes else {
                failure = .modelNotReady
                continue
            }
            return model
        }
        throw LocalGenerationFailure(status: failure)
    }
}

private struct LocalGenerationFailure: Error { let status: OnDeviceModelStatus }

extension NativeInferenceCancellation: IosGenerationCancellation {}

private extension LlamaInferenceFailure {
    var status: OnDeviceModelStatus {
        switch self {
        case .invalidModel: return .modelInvalid
        case .notReady: return .modelNotReady
        case .requestTooLarge: return .requestTooLarge
        case .failed: return .failed
        }
    }
}
