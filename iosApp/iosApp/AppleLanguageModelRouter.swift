import Foundation
import Shared

struct IosLanguageModelCandidate {
    let model: IosLanguageModelBridge
    let qualityRank: (String) -> Int

    init(model: IosLanguageModelBridge, qualityRank: @escaping (String) -> Int) {
        self.model = model
        self.qualityRank = qualityRank
    }
}

/// KMP depends on one port. Providers are replaceable and selected by capability plus deployment rank.
final class AppleLanguageModelRouter: IosLanguageModelBridge {
    private let candidates: [IosLanguageModelCandidate]
    private let failureLock = NSLock()
    private var failures: [Int: ProviderFailure] = [:]

    init(candidates: [IosLanguageModelCandidate]? = nil) {
        self.candidates = candidates ?? Self.productionCandidates()
        precondition(!self.candidates.isEmpty)
    }

    func availability(languageTag: String) -> OnDeviceModelStatus {
        let evaluated = evaluatedCandidates(languageTag: languageTag)
        if evaluated.contains(where: { $0.status == .ready }) { return .ready }
        return evaluated.first {
            $0.status == .modelInvalid || $0.status == .modelMissing || $0.status == .modelNotReady
        }?.status ?? evaluated[0].status
    }

    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        let operation = RouterGeneration(router: self, request: request, observer: observer)
        operation.start()
        return operation
    }

    /// Reprovisioning explicitly resets invalid-model quarantine; app restart also resets it.
    func resetProviderFailures() {
        failureLock.lock(); failures.removeAll(); failureLock.unlock()
    }

    fileprivate func readyCandidates(languageTag: String) -> [(Int, IosLanguageModelBridge)] {
        evaluatedCandidates(languageTag: languageTag).filter { $0.status == .ready }.sorted {
            $0.rank == $1.rank ? $0.index < $1.index : $0.rank > $1.rank
        }.map { ($0.index, $0.candidate.model) }
    }

    fileprivate func quarantine(index: Int, reason: OnDeviceModelStatus) {
        guard reason == .modelInvalid || reason == .modelNotReady || reason == .failed else { return }
        failureLock.lock()
        failures[index] = ProviderFailure(status: reason, expiry: reason == .modelInvalid ? nil : Date().addingTimeInterval(30))
        failureLock.unlock()
    }

    private func evaluatedCandidates(languageTag: String) -> [(candidate: IosLanguageModelCandidate, status: OnDeviceModelStatus, rank: Int, index: Int)] {
        candidates.enumerated().map { index, candidate in
            failureLock.lock()
            let failure = failures[index]
            let quarantined = failure.map { $0.expiry == nil || $0.expiry! > Date() } ?? false
            if !quarantined { failures.removeValue(forKey: index) }
            failureLock.unlock()
            return (candidate: candidate,
                    status: quarantined ? (failure?.status ?? candidate.model.availability(languageTag: languageTag))
                        : candidate.model.availability(languageTag: languageTag),
                    rank: candidate.qualityRank(languageTag), index: index)
        }
    }

    private static func productionCandidates() -> [IosLanguageModelCandidate] {
        var providers = LlamaOnDeviceLanguageModel.productionProviders().map { local in
            IosLanguageModelCandidate(model: local, qualityRank: { local.qualityRank(languageTag: $0) })
        }
        providers.append(IosLanguageModelCandidate(model: AppleOnDeviceLanguageModel(), qualityRank: { _ in 300 }))
        if let coreAI = CoreAiModelProvider.makeIfSupported() {
            // An installed CoreAI package is another executor, not automatic proof of higher quality.
            providers.append(IosLanguageModelCandidate(model: coreAI, qualityRank: { _ in 140 }))
        }
        return providers
    }

    private struct ProviderFailure { let status: OnDeviceModelStatus; let expiry: Date? }
}

/// A provider can fail over only before producing a snapshot, so an answer/action is never replayed.
private final class RouterGeneration: IosGenerationCancellation {
    private let router: AppleLanguageModelRouter
    private let request: OnDeviceGenerationRequest
    private let observer: IosLanguageModelObserver
    private let lock = NSRecursiveLock()
    private var attempted = Set<Int>()
    private var attempt = 0
    private var cancelled = false
    private var terminal = false
    private var hasSnapshot = false
    private var active: IosGenerationCancellation?

    init(router: AppleLanguageModelRouter, request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) {
        self.router = router; self.request = request; self.observer = observer
    }

    func start() { tryNext(lastFailure: nil) }

    func cancel() {
        lock.lock(); cancelled = true; let current = active; active = nil; lock.unlock()
        current?.cancel()
    }

    private func tryNext(lastFailure: OnDeviceModelStatus?) {
        lock.lock()
        guard !cancelled, !terminal else { lock.unlock(); return }
        guard let candidate = router.readyCandidates(languageTag: request.languageTag).first(where: { !attempted.contains($0.0) }) else {
            terminal = true
            let reason = lastFailure ?? router.availability(languageTag: request.languageTag)
            lock.unlock()
            observer.onFailure(reason: reason)
            return
        }
        attempted.insert(candidate.0); attempt += 1
        let currentAttempt = attempt
        lock.unlock()
        let forwarding = RouterObserver(owner: self, provider: candidate.0, attempt: currentAttempt)
        let cancellation = candidate.1.start(request: request, observer: forwarding)
        lock.lock()
        let obsolete = cancelled || terminal || attempt != currentAttempt
        if !obsolete { active = cancellation }
        lock.unlock()
        if obsolete { cancellation.cancel() }
    }

    fileprivate func snapshot(_ value: String, attempt: Int) {
        lock.lock()
        guard !cancelled, !terminal, self.attempt == attempt else { lock.unlock(); return }
        hasSnapshot = true
        lock.unlock()
        observer.onSnapshot(value: value)
    }

    fileprivate func complete(attempt: Int) {
        lock.lock()
        guard !cancelled, !terminal, self.attempt == attempt else { lock.unlock(); return }
        terminal = true; active = nil
        lock.unlock()
        observer.onComplete()
    }

    fileprivate func failed(_ reason: OnDeviceModelStatus, provider: Int, attempt: Int) {
        lock.lock()
        guard !cancelled, !terminal, self.attempt == attempt else { lock.unlock(); return }
        let mayRetry = !hasSnapshot && (reason == .modelInvalid || reason == .modelNotReady || reason == .failed)
        let previous = active; active = nil
        if !mayRetry { terminal = true }
        lock.unlock()
        previous?.cancel()
        if mayRetry {
            router.quarantine(index: provider, reason: reason)
            tryNext(lastFailure: reason)
        } else { observer.onFailure(reason: reason) }
    }
}

private final class RouterObserver: IosLanguageModelObserver {
    private let owner: RouterGeneration
    private let provider: Int
    private let attempt: Int
    init(owner: RouterGeneration, provider: Int, attempt: Int) { self.owner = owner; self.provider = provider; self.attempt = attempt }
    func onSnapshot(value: String) { owner.snapshot(value, attempt: attempt) }
    func onComplete() { owner.complete(attempt: attempt) }
    func onFailure(reason: OnDeviceModelStatus) { owner.failed(reason, provider: provider, attempt: attempt) }
}
