// Type-only stand-in for the KMP bridge when testing the native router on macOS.
// Production never links this module; the app build verifies actual Kotlin/Swift interoperability.
public enum OnDeviceModelStatus {
    case ready, modelMissing, deviceUnsupported, languageUnsupported, modelNotReady, modelInvalid, requestTooLarge, failed
}
public struct OnDeviceGenerationRequest {
    public let languageTag: String
    public init(languageTag: String) { self.languageTag = languageTag }
}
public protocol IosLanguageModelBridge: AnyObject {
    func availability(languageTag: String) -> OnDeviceModelStatus
    func start(request: OnDeviceGenerationRequest, observer: IosLanguageModelObserver) -> IosGenerationCancellation
}
public protocol IosLanguageModelObserver: AnyObject {
    func onSnapshot(value: String)
    func onComplete()
    func onFailure(reason: OnDeviceModelStatus)
}
public protocol IosGenerationCancellation: AnyObject { func cancel() }
