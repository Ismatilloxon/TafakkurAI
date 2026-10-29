# Native iOS surfaces

The existing app is Kotlin Multiplatform/Compose with a SwiftUI host. iOS deployment target remains 18.0. The new `TafakkurWidgets` WidgetKit extension is a target dependency embedded in `TafakkurAI.app/PlugIns`; `NativeSurfaces` Swift models, intents, localization and ActivityAttributes are compiled into both targets.

## Delivered native surface behavior

Ten separately named gallery choices cover today, prayer, Qur’an, habits, dhikr/adhkar, reviews, learning, journal/gratitude, finance and balance. Small/medium/large and accessory inline/circular/rectangular sizes consume the shared snapshot. Larger sizes show actionable rows. Empty previews contain no invented personal data. Shared scheduled card updates advance the next prayer and its tracking actions while offline. Expiry timeline entries remove private details and all commands without requiring an app launch.

ActivityKit renders focus, break, prayer, dhikr/adhkar and review sessions on the Lock Screen and in compact/minimal/expanded Dynamic Island presentations. Timers use epoch deadlines and system timer text rather than background polling. Native activities reconcile against shared sessions, end immediately on logout/removal and respect each shared session’s expiry, capped at seven hours and fifty-nine minutes. Display text/action count are bounded for ActivityKit's 4 KB payload limit. Expired content becomes stale and hides mutation controls; opening returns to the source session. The system controls activity placement and availability.

Qur’an playback retains the existing `IosAyahAudioPlayer` integration with `MPNowPlayingInfoCenter`, play/pause/next/previous commands, and the app-global playback audio session. The extension does not duplicate system Now Playing.

## Mutation, process death, privacy

`SurfaceCommandIntent` conforms to `LiveActivityIntent`, is declared in both targets, requires authentication, and executes in the containing app. It is hidden from Shortcuts and awaits ActivityKit reconciliation before returning, so starts retain the intent execution permission. `NativeSurfaceCoordinator.start` checks protected storage and calls the idempotent `initializeIosApp` entry point before installing the shared publisher. No widget code opens a database. Commands retain the shared JSON unchanged and check snapshot expiry, account and local date before invoking shared validation/transactions.

Deep links only navigate through `tafakkur://surface/<encoded-route>`. App scene activation refreshes the snapshot and reconciles activities. The app-group file uses atomic writes with complete file protection and is excluded from backup. Widgets mark personal content as privacy-sensitive. The shared snapshot owns financial-detail consent and emits empty data on logout; native activities are removed on that same publication. A native cache is only a disposable read model.

App Group identifier: `group.com.example.tafakkurai.TafakkurAI`. Both containing-app and extension provisioning profiles must grant this group for device distribution. The extension needs no HealthKit, location, audio, network, Keychain or background execution entitlement. Permission denial or ActivityKit limits leave the in-app session usable.

## Verification evidence

- `python3 scripts/check_build_hooks.py`: passed before each compilation; the sole executable Xcode phase remains the documented Kotlin framework build. The Xcode project remains protected with `uchg` after target edits.
- `plutil -lint` on project, two Info.plists and two entitlement files: passed.
- `xcrun swiftc -typecheck -target arm64-apple-ios18.0-simulator -sdk <installed iPhoneSimulator SDK> -D WIDGET_EXTENSION iosApp/NativeSurfaces/*.swift iosApp/TafakkurWidgets/*.swift`: passed.
- `xcodebuild -project iosApp/iosApp.xcodeproj -target TafakkurWidgets -configuration Debug -sdk iphonesimulator -arch arm64 CODE_SIGNING_ALLOWED=NO SYMROOT="$PWD/build/native-surfaces-extension" build`: **BUILD SUCCEEDED**, including App Intents metadata extraction. Log: `build/native-surfaces-extension-build.log`.
- `xcrun swiftc iosApp/NativeSurfaces/SurfaceSnapshot.swift iosApp/Tests/NativeSurfaceModelChecks.swift -o build/NativeSurfaceModelChecks && build/NativeSurfaceModelChecks`: passed. Covers fresh/expired/signed-out/unsupported data, account/date rejection, intact opaque commands, timer conversion, missing progress, malformed JSON, ActivityKit presentation bounds, shared-session expiry, offline prayer transitions and all ten navigation routes.
- Native string catalogs contain identical keys for English, Uzbek Latin, Uzbek Cyrillic and Russian.

The full host-app build and Simulator end-to-end flows are coordinated by the parent task after rebuilding the shared Kotlin framework. Extension build/typecheck alone does not establish process-death execution, real-account sync, physical-device provisioning, Lock Screen privacy behavior or Now Playing playback correctness on hardware.

Reference: Apple’s [interactive widget and Live Activity documentation](https://developer.apple.com/documentation/widgetkit/adding-interactivity-to-widgets-and-live-activities) confirms LiveActivityIntent execution in the containing process and timeline reloads following interactions. [LiveActivityIntent](https://developer.apple.com/documentation/appintents/liveactivityintent) documents starting a Live Activity from an intent execution.
