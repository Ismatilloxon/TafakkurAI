import Foundation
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
final class LocalLlamaRuntime {
    private let model: OpaquePointer
    private let context: OpaquePointer
    private let vocabulary: OpaquePointer
    private let descriptor: LocalGGUFModelPackage.Model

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
        contextParameters.n_batch = 128
        contextParameters.n_ubatch = 128
        contextParameters.n_seq_max = 1
        contextParameters.n_threads = Int32(max(1, min(4, ProcessInfo.processInfo.processorCount - 2)))
        contextParameters.n_threads_batch = contextParameters.n_threads
        contextParameters.abort_callback_data = Unmanaged.passUnretained(cancellation).toOpaque()
        contextParameters.abort_callback = { data in
            guard let data else { return true }
            return Unmanaged<NativeInferenceCancellation>.fromOpaque(data).takeUnretainedValue().isCancelled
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

    func generate(request: NativeModelGenerationRequest, cancellation: NativeInferenceCancellation,
                  onSnapshot: (String) -> Void) throws {
        let prompt = Self.chatPrompt(system: request.systemPrompt, user: request.userPrompt)
        let tokens = try tokenize(prompt)
        guard tokens.count + Int(request.maxOutputTokens) < Int(llama_n_ctx(context)) else {
            throw LlamaInferenceFailure.requestTooLarge
        }
        guard let sampler = llama_sampler_chain_init(llama_sampler_chain_default_params()) else {
            throw LlamaInferenceFailure.failed
        }
        defer { llama_sampler_free(sampler) }
        if request.actionSchemaJSON != nil {
            let grammar = try NativeActionSchema.grammar(json: request.actionSchemaJSON!)
            guard let constrained = llama_sampler_init_grammar(vocabulary, grammar, "root") else {
                throw LlamaInferenceFailure.invalidModel
            }
            llama_sampler_chain_add(sampler, constrained)
        }
        guard let greedy = llama_sampler_init_greedy() else { throw LlamaInferenceFailure.failed }
        llama_sampler_chain_add(sampler, greedy)
        var input = tokens
        for offset in stride(from: 0, to: input.count, by: 128) {
            try cancellation.check()
            let length = min(128, input.count - offset)
            let result = input.withUnsafeMutableBufferPointer { buffer in
                llama_decode(context, llama_batch_get_one(buffer.baseAddress!.advanced(by: offset), Int32(length)))
            }
            guard result == 0 else { try cancellation.check(); throw LlamaInferenceFailure.failed }
        }
        var output = Data()
        var completed = false
        for _ in 0..<Int(request.maxOutputTokens) {
            try cancellation.check()
            var token = llama_sampler_sample(sampler, context, -1)
            if llama_vocab_is_eog(vocabulary, token) { completed = true; break }
            output.append(contentsOf: try piece(token))
            guard output.count <= 65_536 else { throw LlamaInferenceFailure.failed }
            if let snapshot = String(data: output, encoding: .utf8) {
                guard snapshot.count <= 16_384 else { throw LlamaInferenceFailure.failed }
                onSnapshot(snapshot)
            }
            let result = withUnsafeMutablePointer(to: &token) {
                llama_decode(context, llama_batch_get_one($0, 1))
            }
            guard result == 0 else { try cancellation.check(); throw LlamaInferenceFailure.failed }
        }
        guard let final = String(data: output, encoding: .utf8), !final.isEmpty else {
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
