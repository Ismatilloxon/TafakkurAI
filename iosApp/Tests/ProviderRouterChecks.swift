import Foundation
import Shared

@main
enum ProviderRouterChecks {
    static func main() throws {
        let request = OnDeviceGenerationRequest(languageTag: "uz-Latn")
        func candidate(_ model: FakeModel, _ rank: Int) -> IosLanguageModelCandidate {
            IosLanguageModelCandidate(model: model, qualityRank: { _ in rank })
        }
        func require(_ condition: @autoclosure () -> Bool) throws {
            if !condition() { throw TestFailure.assertion }
        }
        var checks = 0

        let unavailable = FakeModel(status: .modelNotReady)
        let good = FakeModel { $0.onSnapshot(value: "ready"); $0.onComplete() }
        let ranking = AppleLanguageModelRouter(candidates: [candidate(unavailable, 400), candidate(good, 200)])
        let first = Observer()
        _ = ranking.start(request: request, observer: first)
        try require(first.values == ["ready"] && good.starts == 1 && unavailable.starts == 0)
        checks += 1

        let invalid = FakeModel { $0.onFailure(reason: .modelInvalid) }
        let fallback = FakeModel { $0.onSnapshot(value: "valid"); $0.onComplete() }
        let failover = AppleLanguageModelRouter(candidates: [candidate(invalid, 400), candidate(fallback, 200)])
        let second = Observer()
        _ = failover.start(request: request, observer: second)
        _ = failover.start(request: request, observer: Observer())
        try require(second.values == ["valid"] && second.completed == 1 && second.failures.isEmpty && invalid.starts == 1 && fallback.starts == 2)
        checks += 1
        failover.resetProviderFailures()
        _ = failover.start(request: request, observer: Observer())
        try require(invalid.starts == 2)
        checks += 1

        let partial = FakeModel { $0.onSnapshot(value: "partial"); $0.onFailure(reason: .failed) }
        let unused = FakeModel { $0.onSnapshot(value: "duplicate"); $0.onComplete() }
        let noReplay = AppleLanguageModelRouter(candidates: [candidate(partial, 400), candidate(unused, 200)])
        let third = Observer()
        _ = noReplay.start(request: request, observer: third)
        try require(third.values == ["partial"] && third.failures.count == 1 && unused.starts == 0)
        checks += 1

        let allBad = AppleLanguageModelRouter(candidates: [candidate(FakeModel { $0.onFailure(reason: .failed) }, 400), candidate(FakeModel { $0.onFailure(reason: .modelInvalid) }, 200)])
        let fourth = Observer()
        _ = allBad.start(request: request, observer: fourth)
        try require(fourth.failures == [.modelInvalid] && fourth.completed == 0)
        checks += 1

        let waiting = FakeModel { _ in }
        let cancellable = AppleLanguageModelRouter(candidates: [candidate(waiting, 200)])
        let fifth = Observer()
        let cancellation = cancellable.start(request: request, observer: fifth)
        cancellation.cancel()
        waiting.latestObserver?.onSnapshot(value: "late")
        waiting.latestObserver?.onComplete()
        try require(fifth.values.isEmpty && fifth.completed == 0 && waiting.cancellation.cancelled)
        checks += 1

        let unsupportedApple = FakeModel(status: .languageUnsupported)
        let matchingOnly = AppleLanguageModelRouter(candidates: [candidate(FakeModel { $0.onFailure(reason: .modelInvalid) }, 200), candidate(unsupportedApple, 150)])
        let sixth = Observer()
        _ = matchingOnly.start(request: request, observer: sixth)
        try require(unsupportedApple.starts == 0 && sixth.failures == [.modelInvalid])
        checks += 1
        print("PASS \(checks) native provider router checks")
    }

    private enum TestFailure: Error { case assertion }
}

private final class FakeModel: IosLanguageModelBridge {
    let status: OnDeviceModelStatus
    let script: (IosLanguageModelObserver) -> Void
    var starts = 0
    var latestObserver: IosLanguageModelObserver?
    let cancellation = FakeCancellation()
    init(status: OnDeviceModelStatus = .ready, script: @escaping (IosLanguageModelObserver) -> Void = { _ in }) {
        self.status = status; self.script = script
    }
    func availability(languageTag: String) -> OnDeviceModelStatus { status }
    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        starts += 1; latestObserver = observer; script(observer); return cancellation
    }
}

private final class FakeCancellation: IosGenerationCancellation {
    var cancelled = false
    func cancel() { cancelled = true }
}

private final class Observer: IosLanguageModelObserver {
    var values: [String] = []
    var failures: [OnDeviceModelStatus] = []
    var completed = 0
    func onSnapshot(value: String) { values.append(value) }
    func onFailure(reason: OnDeviceModelStatus) { failures.append(reason) }
    func onComplete() { completed += 1 }
}
