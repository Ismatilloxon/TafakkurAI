import SwiftUI
import Shared

@main
struct iOSApp: App {
    @State private var privateStorageReady: Bool

    init() {
        _privateStorageReady = State(initialValue: LocalDataProtection.configure())
        let localCipher = AppleLocalAiCipher()
        #if DEBUG
        localCipher.runStartupProbe()
        #endif
        IosAiCapabilities.shared.install(model: AppleLanguageModelRouter(), cipher: localCipher)
    }

    var body: some Scene {
        WindowGroup {
            if privateStorageReady {
                ContentView()
            } else {
                VStack(spacing: 20) {
                    Text("storage.protection_unavailable")
                        .multilineTextAlignment(.center)
                    Button("storage.retry") {
                        privateStorageReady = LocalDataProtection.configure()
                    }
                    .buttonStyle(.borderedProminent)
                }
                .padding(24)
            }
        }
    }
}
