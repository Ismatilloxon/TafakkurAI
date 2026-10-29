import AVFoundation
import SwiftUI
import Shared

@main
struct iOSApp: App {
    @State private var privateStorageReady: Bool
    // The audio session is app-global state, so the host app owns it — without a
    // .playback category the ringer switch silences recitation.
    init() {
        _privateStorageReady = State(initialValue: LocalDataProtection.configure())
        let localCipher = AppleLocalAiCipher()
        #if DEBUG
        localCipher.runStartupProbe()
        #endif
        IosAiCapabilities.shared.install(model: AppleLanguageModelRouter(), cipher: localCipher)
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        try? AVAudioSession.sharedInstance().setActive(true)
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
