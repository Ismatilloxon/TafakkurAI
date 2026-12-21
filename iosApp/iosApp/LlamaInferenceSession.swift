import Foundation
#if canImport(UIKit)
import UIKit
#endif
#if canImport(llama)
import llama
#endif

struct NativeModelGenerationRequest {
    let systemPrompt: String
    let userPrompt: String
    let maxOutputTokens: Int
    let actionSchemaJSON: String?
}

enum LlamaInferenceFailure: Error { case invalidModel, notReady, requestTooLarge, failed }

final class NativeInferenceCancellation {
    private let lock = NSLock()
    private var cancelled = false
    var isCancelled: Bool { lock.lock(); defer { lock.unlock() }; return cancelled }
    func cancel() { lock.lock(); cancelled = true; lock.unlock() }
    func check() throws { if isCancelled { throw CancellationError() } }
}

#if canImport(llama)
/// Which cancellation the native abort callback should consult right now.
///
/// A runtime outlives one request so the weights are not reloaded for every turn, while the
/// cancellation belongs to the request. The callback is handed this box, which the runtime owns
/// for its whole lifetime, instead of a request's object: passing an unretained request-scoped
/// object to C and then reusing the runtime would leave the callback reading freed memory.
private final class CancellationSlot {
    private let lock = NSLock()
    private var current: NativeInferenceCancellation?

    var isCancelled: Bool {
        lock.lock(); defer { lock.unlock() }
        return current?.isCancelled ?? false
    }

    func use(_ cancellation: NativeInferenceCancellation?) {
        lock.lock(); current = cancellation; lock.unlock()
    }
}

final class LocalLlamaRuntime {
    private let model: OpaquePointer
    private let context: OpaquePointer
    private let vocabulary: OpaquePointer
    private let descriptor: LocalGGUFModelPackage.Model
    private let slot = CancellationSlot()

    /// Qwen3.5's published non-thinking sampling settings, with a repetition penalty added.
    private static let topK: Int32 = 20
    private static let topP: Float = 0.8
    private static let temperature: Float = 0.7
    private static let penaltyLastTokens: Int32 = 128
    private static let penaltyRepeat: Float = 1.1
    private static let penaltyFrequency: Float = 0
    private static let penaltyPresent: Float = 0
    /// A fixed seed keeps a reply reproducible for support and tests; nothing here is secret.
    private static let seed: UInt32 = 1
    /// Prompt tokens per decode call. The prompt is the long part of a turn on a phone.
    private static let prefillBatch: UInt32 = 512
    /// Tokens between delivered snapshots. Each one re-decodes the whole reply and hops to the
    /// main thread, so emitting per token made a long answer quadratic and the list jump.
    private static let snapshotInterval = 8

    private static let initialize: Void = {
        // The runtime's normal diagnostic output may include decoded token/prompt data.
        llama_log_set({ _, _, _ in }, nil)
        llama_backend_init()
    }()

    init(file: URL, descriptor: LocalGGUFModelPackage.Model, cancellation: NativeInferenceCancellation) throws {
        _ = Self.initialize
        self.descriptor = descriptor
        var parameters = llama_model_default_params()
        #if targetEnvironment(simulator)
        parameters.n_gpu_layers = 0
        #else
        parameters.n_gpu_layers = 99
        #endif
        parameters.progress_callback_user_data = Unmanaged.passUnretained(cancellation).toOpaque()
        parameters.progress_callback = { _, data in
            guard let data else { return false }
            return !Unmanaged<NativeInferenceCancellation>.fromOpaque(data).takeUnretainedValue().isCancelled
        }
        guard let model = llama_model_load_from_file(file.path, parameters) else {
            try cancellation.check()
            throw LlamaInferenceFailure.invalidModel
        }
        self.model = model
        var contextParameters = llama_context_default_params()
        contextParameters.n_ctx = UInt32(descriptor.contextTokens)
        contextParameters.n_batch = Self.prefillBatch
        contextParameters.n_ubatch = Self.prefillBatch
        contextParameters.n_seq_max = 1
        contextParameters.n_threads = Int32(max(1, min(4, ProcessInfo.processInfo.processorCount - 2)))
        contextParameters.n_threads_batch = contextParameters.n_threads
        contextParameters.abort_callback_data = Unmanaged.passUnretained(slot).toOpaque()
        contextParameters.abort_callback = { data in
            guard let data else { return true }
            return Unmanaged<CancellationSlot>.fromOpaque(data).takeUnretainedValue().isCancelled
        }
        guard let context = llama_init_from_model(model, contextParameters) else {
            llama_model_free(model)
            try cancellation.check()
            throw LlamaInferenceFailure.notReady
        }
        self.context = context
        self.vocabulary = llama_model_get_vocab(model)
    }

    deinit { llama_free(context); llama_model_free(model) }

    /// Describes which model this runtime loaded, so a cache can tell whether it can be reused.
    var modelId: String { descriptor.modelId }

    func generate(request: NativeModelGenerationRequest, cancellation: NativeInferenceCancellation,
                  onSnapshot: (String) -> Void) throws {
        slot.use(cancellation)
        // Each turn selects its own bounded context, and a reused runtime must not answer from the
        // previous conversation's keys. Cleared on entry, so an interrupted turn leaves nothing.
        llama_memory_clear(llama_get_memory(context), true)
        defer { slot.use(nil) }
        let prompt = Self.chatPrompt(system: request.systemPrompt, user: request.userPrompt)
        let tokens = try tokenize(prompt)
        guard tokens.count + Int(request.maxOutputTokens) < Int(llama_n_ctx(context)) else {
            throw LlamaInferenceFailure.requestTooLarge
        }
        guard let sampler = llama_sampler_chain_init(llama_sampler_chain_default_params()) else {
            throw LlamaInferenceFailure.failed
        }
        defer { llama_sampler_free(sampler) }
        if let schema = request.actionSchemaJSON {
            // An action is parsed, replayed and previewed, so it is decoded greedily under the
            // grammar: the same message must classify the same way every time.
            let grammar = try NativeActionSchema.grammar(json: schema)
            guard let constrained = llama_sampler_init_grammar(vocabulary, grammar, "root") else {
                throw LlamaInferenceFailure.invalidModel
            }
            llama_sampler_chain_add(sampler, constrained)
            guard let greedy = llama_sampler_init_greedy() else { throw LlamaInferenceFailure.failed }
            llama_sampler_chain_add(sampler, greedy)
        } else {
            // Prose needs a repetition penalty. A 0.8-2B model decoded greedily with none repeats
            // a sentence until it hits the token cap, which is what the answers looked like; the
            // prompt cannot ask its way out of a sampler that has no penalty in it.
            // Penalties search the candidate set, so truncation samplers run first.
            guard let topK = llama_sampler_init_top_k(Self.topK),
                  let topP = llama_sampler_init_top_p(Self.topP, 1),
                  let penalties = llama_sampler_init_penalties(
                      llama_vocab_n_tokens(vocabulary),
                      Self.penaltyLastTokens,
                      Self.penaltyRepeat,
                      Self.penaltyFrequency,
                      Self.penaltyPresent
                  ),
                  let temperature = llama_sampler_init_temp(Self.temperature),
                  let distribution = llama_sampler_init_dist(Self.seed)
            else { throw LlamaInferenceFailure.failed }
            llama_sampler_chain_add(sampler, topK)
            llama_sampler_chain_add(sampler, topP)
            llama_sampler_chain_add(sampler, penalties)
            llama_sampler_chain_add(sampler, temperature)
            llama_sampler_chain_add(sampler, distribution)
        }
        var input = tokens
        let batch = Int(Self.prefillBatch)
        for offset in stride(from: 0, to: input.count, by: batch) {
            try cancellation.check()
            let length = min(batch, input.count - offset)
            let result = input.withUnsafeMutableBufferPointer { buffer in
                llama_decode(context, llama_batch_get_one(buffer.baseAddress!.advanced(by: offset), Int32(length)))
            }
            guard result == 0 else { try cancellation.check(); throw LlamaInferenceFailure.failed }
        }
        var output = Data()
        var completed = false
        var sinceSnapshot = 0
        for _ in 0..<Int(request.maxOutputTokens) {
            try cancellation.check()
            var token = llama_sampler_sample(sampler, context, -1)
            if llama_vocab_is_eog(vocabulary, token) { completed = true; break }
            output.append(contentsOf: try piece(token))
            guard output.count <= 65_536 else { throw LlamaInferenceFailure.failed }
            sinceSnapshot += 1
            if sinceSnapshot >= Self.snapshotInterval, let snapshot = String(data: output, encoding: .utf8) {
                guard snapshot.count <= 16_384 else { throw LlamaInferenceFailure.failed }
                sinceSnapshot = 0
                onSnapshot(snapshot)
            }
            let result = withUnsafeMutablePointer(to: &token) {
                llama_decode(context, llama_batch_get_one($0, 1))
            }
            guard result == 0 else { try cancellation.check(); throw LlamaInferenceFailure.failed }
        }
        // Snapshots are throttled, so the response ceiling is enforced here as well as in the loop.
        guard let final = String(data: output, encoding: .utf8), !final.isEmpty, final.count <= 16_384 else {
            throw LlamaInferenceFailure.failed
        }
        if request.actionSchemaJSON != nil {
            guard completed, (try? JSONSerialization.jsonObject(with: output)) is [String: Any] else {
                throw LlamaInferenceFailure.failed
            }
        }
        onSnapshot(final)
    }

    private func tokenize(_ text: String) throws -> [llama_token] {
        let length = Int32(text.utf8.count)
        let count = llama_tokenize(vocabulary, text, length, nil, 0, true, true)
        guard count < 0, count != Int32.min, -count <= Int32(descriptor.contextTokens) else {
            throw LlamaInferenceFailure.requestTooLarge
        }
        var tokens = [llama_token](repeating: 0, count: Int(-count))
        let actual = llama_tokenize(vocabulary, text, length, &tokens, -count, true, true)
        guard actual > 0, actual <= -count else { throw LlamaInferenceFailure.failed }
        return Array(tokens.prefix(Int(actual)))
    }

    private func piece(_ token: llama_token) throws -> [UInt8] {
        var buffer = [CChar](repeating: 0, count: 256)
        var length = llama_token_to_piece(vocabulary, token, &buffer, 256, 0, false)
        if length < 0 {
            guard length != Int32.min, -length <= 65_536 else { throw LlamaInferenceFailure.failed }
            buffer = [CChar](repeating: 0, count: Int(-length))
            length = llama_token_to_piece(vocabulary, token, &buffer, -length, 0, false)
        }
        guard length >= 0, Int(length) <= buffer.count else { throw LlamaInferenceFailure.failed }
        return buffer.prefix(Int(length)).map { UInt8(bitPattern: $0) }
    }

    /// Reviewed Qwen3.5 text template with enable_thinking=false, matching upstream tokenizer_config.
    private static func chatPrompt(system: String, user: String) -> String {
        func escaped(_ value: String) -> String {
            value.replacingOccurrences(of: "<|", with: "＜|").replacingOccurrences(of: "|>", with: "|＞")
        }
        return "<|im_start|>system\n" + escaped(system) + "<|im_end|>\n"
            + "<|im_start|>user\n" + escaped(user) + "<|im_end|>\n"
            + "<|im_start|>assistant\n<think>\n\n</think>\n\n"
    }
}
#endif

#if canImport(llama)
/// Keeps the loaded weights between turns.
///
/// Every message runs the intent classifier and then the chat responder, and a runtime built per
/// call re-read the model from disk and re-prefilled its prompt both times — roughly a gigabyte
/// of reads twice per question, which is most of what the wait consisted of. The cache holds the
/// most recent runtime only, is touched from one serial inference queue, and gives the weights
/// back on memory pressure, on backgrounding, and after an idle period, because a cached model is
/// the largest allocation in the process.
final class LlamaRuntimeCache {
    private let queue: DispatchQueue
    private let idleSeconds: TimeInterval
    private var cached: LocalLlamaRuntime?
    private var idlePurge: DispatchWorkItem?
    private var observers: [NSObjectProtocol] = []

    init(queue: DispatchQueue, idleSeconds: TimeInterval = 120) {
        self.queue = queue
        self.idleSeconds = idleSeconds
        #if canImport(UIKit)
        let center = NotificationCenter.default
        for name in [UIApplication.didReceiveMemoryWarningNotification,
                     UIApplication.didEnterBackgroundNotification] {
            observers.append(center.addObserver(forName: name, object: nil, queue: nil) { [weak self] _ in
                self?.purge()
            })
        }
        #endif
    }

    deinit { observers.forEach(NotificationCenter.default.removeObserver) }

    /// Reuses the loaded model when it is the one asked for. Call only from the inference queue.
    func runtime(modelId: String, make: () throws -> LocalLlamaRuntime) throws -> LocalLlamaRuntime {
        dispatchPrecondition(condition: .onQueue(queue))
        idlePurge?.cancel()
        idlePurge = nil
        if let cached, cached.modelId == modelId { return cached }
        // Release the previous weights before loading the next set, never both at once.
        cached = nil
        let runtime = try make()
        cached = runtime
        return runtime
    }

    /// Starts the idle countdown after a turn. Call only from the inference queue.
    func finish() {
        dispatchPrecondition(condition: .onQueue(queue))
        idlePurge?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.cached = nil }
        idlePurge = work
        queue.asyncAfter(deadline: .now() + idleSeconds, execute: work)
    }

    /// Frees the weights. Safe to call from anywhere; the free itself happens on the queue.
    func purge() {
        queue.async { [weak self] in
            guard let self else { return }
            self.idlePurge?.cancel()
            self.idlePurge = nil
            self.cached = nil
        }
    }
}
#endif
