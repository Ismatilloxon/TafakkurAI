import Shared

// The production router factory is compiled, but tests always inject explicit fake providers.
class AppleOnDeviceLanguageModel: IosLanguageModelBridge {
    func availability(languageTag: String) -> OnDeviceModelStatus { .modelMissing }
    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation {
        fatalError("Router tests inject their provider candidates")
    }
}
final class LlamaOnDeviceLanguageModel: AppleOnDeviceLanguageModel {
    static func productionProviders() -> [LlamaOnDeviceLanguageModel] { [LlamaOnDeviceLanguageModel()] }
    func qualityRank(languageTag: String) -> Int { 0 }
}
enum CoreAiModelProvider {
    static func makeIfSupported() -> IosLanguageModelBridge? { nil }
}
