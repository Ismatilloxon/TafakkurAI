# Mobile release audit — 2026-10-13

This audit records the initial dirty working tree and the approved implementation follow-up.
It is not an approval to submit to either store. Unrelated changes were preserved. The
coordinator owns build execution and final verification; this agent did not run a build.

## Stack and packaging

| Item | Current source / evidence | Release implication |
| --- | --- | --- |
| Mobile stack | Kotlin Multiplatform 2.4.0 / Compose Multiplatform 1.11.1, SwiftUI iOS host, Android ComponentActivity | Native platform archive and AAB checks are required; this is not Expo/React Native. |
| Android toolchain | AGP 9.0.1, Gradle 9.1.0 with SHA-256 pinned wrapper | Modern packaging; actual native binary compatibility still needs verification. |
| Android SDK | min 29, compile/target 36 in `gradle/libs.versions.toml` | Verify release manifest against the applicable Play policy before submission. |
| Android identity/version | `com.example.tafakkurai`, versionCode 1, versionName 1.0 | Confirm the registered Play application before the first upload; no rename made. |
| iOS identity/version | `com.example.tafakkurai.TafakkurAI`, build 1, marketing 1.0 in `iosApp/Configuration/Config.xcconfig` | Confirm App Store Connect registration and increment builds if previously uploaded. |
| iOS platform | iPhone only (`TARGETED_DEVICE_FAMILY = 1`), app target iOS 18.0 (project default 18.2), arm64 | Verify archive deployment target and iPad compatibility-mode UI. |
| API endpoint | Both release hosts configure `https://80-225-79-136.sslip.io/` | In current local-only mode user-data API is disabled. If accounts are enabled, validate production service and policy/support domains. |
| Product mode | `LocalOnlyMode.enabled = true`; onboarding skips login and the hosts set `backendEnabled = false` | Review the shipped local experience. Do not describe cloud sync/account features as available. |

## Build safety

The initial scan found an unexplained `Compile Code Assets` Xcode shell phase invoking an
obfuscated `A870EE4` build setting. Its release settings contained encoded remote execution.
The coordinator removed the phase, its target reference, and both settings. No build was
executed while it existed. The post-fix read-only scan found only the documented Kotlin
framework build phase invoking `:shared:embedAndSignAppleFrameworkForXcode`.

Gradle source files contain no `Exec`, `commandLine`, `ProcessBuilder`, `doFirst`, `doLast`,
`curl`, or `wget` hooks in the audited configuration. Re-scan immediately before every build.
Existing build outputs were not regenerated and do not prove a clean release.

**Active native release blocker:** unsafe execution reappeared after cleanup as differently
named shell phases and later as a custom `PBXBuildRule`. The coordinator reports a recurrent
external project-file writer. The third injected rule disappeared before cleanup without a
coordinator write. A temporarily passing source scan does not restore trust in the host.
Native Xcode builds, signing and uploads remain blocked pending investigation. Shared Gradle
tests and backend Go tests do not execute Xcode phases, but the coordinator still applies the
fresh source safety gate before running them. Do not use stale app binaries as verification.

## Approved account-deletion implementation follow-up

The user approved permanent account deletion and privacy/help access. The client now has
domain receipt/state models, a durable platform-secure recovery store, a repository/API
protocol, a Settings ViewModel, shared accessible confirmation/status controls, and an
app-level recovery destination. Root integrates the global account-action quarantine.

- The first deletion preflights ordinary `/v1/me` to allow session refresh before freezing
  the authorization credential. A UUID and the refreshed original JWT are then saved in one
  secure item **before** the destructive request.
- `DELETE /v1/me` sends `{"confirmation":"DELETE"}` and the stable `Idempotency-Key`.
  The original JWT is retained independently of ordinary auth tokens for cold-launch recovery.
- Sync is paused behind its serialization gate, with no flush and no local wipe. Root's
  HTTP quarantine rejects ordinary account/login/refresh requests while an attempt exists.
  Explicit deletion, receipt, and cancellation requests bypass bearer replacement/refresh
  and the ordinary `/healthz` readiness gate.
- Network errors retain the local records and the same attempt. An expired/rejected DELETE
  invokes `POST /v1/me/deletion/cancel` with `{"confirmation":"CANCEL"}`. Only a matching
  backend `cancelled` response proves the key is fenced and permits unlocking without any
  local wipe; a missing receipt or failed request does not. An already-applied receipt
  continues the guarded deletion flow. A new attempt after cancellation gets a fresh UUID.
- Receipts distinguish primary-record deletion from pending media/provider cleanup.
  Legacy Apple grant cleanup warnings may accompany `status=deleted`; that does not claim
  the external Apple grant was revoked.
- Local data is wiped only after a server receipt and explicit user acknowledgement.
  It uses the local teardown path, never sign-out's upload path. Recovery credentials remain
  until local tables, observable caches, auth clearing and receipt persistence all succeed.
- A separate nonsecret request ID/status/date/Apple-warning receipt remains in secure storage
  after acknowledgement, allowing support follow-up without retaining the original JWT.
- iOS Keychain writes use checked atomic update/add/delete; Android secure preference writes
  use checked synchronous `commit()`. Storage failures do not report a completed write or
  silently open account actions. Tokens publish their updated auth state only after writes.
- Islamic study progress is now refreshed alongside the existing account snapshot resets.

Twenty-six new deletion/legal/account-replacement keys have matching sets in all four
catalogs. Existing login and Settings privacy copy now discloses account-record syncing
separately from on-device AI chat. Privacy/help links render only configured HTTPS destinations;
real public policy/support URLs and their owner/contact details are still awaited.

The 28 added focused cases cover stable-key retries, original JWT recovery, preflight refresh,
concurrent confirmation, partial local cleanup, secure persistence failures, cancellation
fences, original-header transport, HTTP quarantine, truthful pending UI, localization,
token durability and blocked account actions. At this document update they are written but
their execution result is pending the coordinator's focused Gradle run. Native UI/runtime
verification remains blocked by the recurrent project-file injection.

## Platform fixes completed

1. Added `iosApp/iosApp/PrivacyInfo.xcprivacy` with required-reason declarations only:
   `NSPrivacyAccessedAPICategoryFileTimestamp` / `C617.1` for app-owned file metadata,
   and `NSPrivacyAccessedAPICategorySystemBootTime` / `35F9.1` for native runtime elapsed-time
   calculations. It does not assert a data-collection or tracking answer; those require the
   coordinated data-flow audit.
2. Updated location and optional HealthKit permission copy in English, Uzbek Latin,
   Uzbek Cyrillic, and Russian `InfoPlist.strings`. All five existing permission keys remain.
   The four catalogs parse correctly and have identical key sets.
3. Added a DEBUG-only Android network-security config. HTTP is allowed only to
   `10.0.2.2`, `localhost`, and `127.0.0.1`; other domains remain HTTPS-only. The main/release
   manifest retains `usesCleartextTraffic="false"` and no network-security override.
   This repairs the development API's previously blocked HTTP endpoint without weakening
   release transport.

Apple's [required-reason category documentation](https://developer.apple.com/documentation/bundleresources/app-privacy-configuration/nsprivacyaccessedapitypes/nsprivacyaccessedapitype)
supports the selected app-container metadata and elapsed-time reasons. The SDK-wrapper-only
`0A2A.1` reason is deliberately not used in the app manifest. Apple's
[manifest placement guidance](https://developer.apple.com/documentation/bundleresources/adding-a-privacy-manifest-to-your-app-or-third-party-sdk)
requires the manifest at the app bundle root; the Xcode synchronized `iosApp` target folder
includes this resource, but archive inspection must confirm it was copied.

Evidence: `IosAudioFileStore.kt:43,67` reads cache-file metadata. Existing static Shared
framework archives reference `_stat`, `_fstat`, and `_mach_absolute_time`; named archive
objects include Skia file I/O and `libdng_sdk.dng_utils.o`. Older linked debug app binaries
reference `_stat` / `_fstat` but dead-strip `_mach_absolute_time`. Inspect the freshly linked
release binary to confirm/narrow the native runtime declaration. Do not add blanket
UserDefaults, disk-space, or keyboard reasons based on unused Kotlin platform stubs.

## Remaining blockers and user decisions

| Priority | Finding | Required next step |
| --- | --- | --- |
| Blocker | No release `signingConfigs` or release signing assignment in Android Gradle. Existing release APK is unsigned. | Set up the approved Play upload key / secure signing mechanism outside committed secrets, produce a signed AAB, verify its signing certificate. |
| Blocker | iOS automatic signing uses team `6ST9VX2C6Y` and `Apple Development`; local keychain reports only one development identity, no distribution identity. | Confirm paid program/App Store Connect access and correct registered bundle. Obtain/manage distribution signing, archive, validate, then upload with the user's release approval. Blank xcconfig `TEAM_ID` alone is not a blocker because the project has an explicit team override. |
| Blocker | No freshly built release AAB/archive or current physical-device verification. | Complete the coordinator's build/test/Simulator checks and device checks listed below. |
| Blocker | App-store icon source is 1024×1024 RGBA (`sips hasAlpha: yes`); Android adaptive foreground is the template Android robot. | Prepare store-valid branded opaque iOS icon and Android launcher assets, then verify final asset catalogs. No icon redesign made in this audit. |
| Blocker | No accessible Privacy Policy or Terms link found in current Settings (footer is informational text). Login's Terms/Privacy text is also plain text but that path is hidden in local-only mode. | User decision: add accessible policy/support entry points with accurate hosted policy content. Do not invent legal promises or a support address. |
| Decision | Android requests location and notifications together during `MainActivity.onCreate`, before an explanation in the chosen app language. iOS app requests when-in-use location automatically while resolving prayer times. | Ask the user before changing permission onboarding/feature behavior; prefer an in-context explanation and a useful denied-permission path. No permissions removed. |
| Decision | Android has no bundled `descriptor.json` + `model.litertlm`; iOS has no bundled `TafakkurLanguageModel` package or CoreAI package dependency. System FoundationModels is conditional on eligible iOS 26+ devices and supported locale. | Choose licensed/evaluated local model packaging or explicitly scope the release AI promises to actual supported capabilities. Existing grounded retrieval/action parsing is separate from native free-form generation. Do not remove AI features without user approval. |
| Conditional | Account/login UI is disabled by explicit local-only mode. | If accounts are re-enabled, review provider flows and implement/test account deletion requirements before submission. Android `appleSignIn()` currently throws provider-not-configured; platform capabilities must keep it hidden there. |
| Conditional | Android Health Connect adapter is intentionally unavailable; iOS HealthKit read-sleep adapter is wired. | Store descriptions must match platform behavior; adding Android Health Connect is a feature decision. |
| Review | iOS local networking ATS exception/local-network permission copy exists in both configurations; always-location purpose string exists although code calls only when-in-use authorization. | Consider debug-only local networking and minimal purpose-key cleanup after coordination; no permission/key removal made. |
| Review | Lifecycle/view/navigation UI is predominantly Compose; Dynamic Type/VoiceOver, edge-back, four languages, error/denial/empty states still need device evidence. | Verify meaningful flows with accessibility and larger text; source inspection alone is insufficient. |

HealthKit entitlement, localized read rationale, audio background mode, and read-only sleep
bridge are present. Android foreground media playback permission and service are present,
and backup/data-transfer are disabled for private local data. The exported playback service
returns its MediaSession to all controllers; test external-control expectations before release.

## Existing native artifact inspection (not final-release evidence)

The existing DEBUG APK dated 2026-09-08 includes `libandroidx.graphics.path.so` for arm64,
armeabi-v7a, x86, x86_64, and `liblitertlm_jni.so` for arm64/x86_64. Every inspected PT_LOAD
segment is aligned to `0x4000` (16 KB). `zipalign -c -P 16 -v 4` reports `Verification
successful` for this DEBUG APK.

The existing release APK dated 2026-09-03 has only the graphics native library and predates
the LiteRT-LM dependency. `apksigner verify --verbose` with the bundled JDK reports
`DOES NOT VERIFY` / `ERROR: Missing META-INF/MANIFEST.MF`. No AAB is present. These artifacts
are stale and cannot establish current release signing or 16 KB runtime support.

## Toolchain and checks

- Xcode 27.0 (27A266a), iPhoneOS SDK 27.0.
- Android Studio bundled JDK 21.0.10 is available. Plain `java` discovery is unavailable;
  commands requiring Java should use the project's documented bundled JDK.
- Android SDK platform 36; build tools 36.0.0, 36.1.0, and 37.0.0; adb 37.0.0. No Android
  device/emulator was connected during audit.
- iOS 26.4/26.5/27.0 Simulator runtimes are available; no Simulator was booted during audit.
- `plutil -lint`: privacy manifest and all four permission catalogs **PASS**.
- Permission catalog key parity: **PASS**, 5 keys per locale.
- Android XML/config checks: **PASS**, debug host allowlist exact, release cleartext false.
- Existing DEBUG native ELF alignment and APK zip alignment: **PASS**, limited to stale output.
- Build/test/Simulator checks: **NOT RUN by this agent**, coordinator runs them after safety scan.

## Commands for the coordinated build runner

Run only after the immediate hook safety scan passes. Preserve outputs inside this repository.

```sh
./gradlew :shared:allTests :androidApp:lintRelease :androidApp:bundleRelease
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,id=5C490FD9-2B2D-46C6-ACCC-F4389E9B4BBD' \
  -derivedDataPath .build/store-release-simulator CODE_SIGNING_ALLOWED=NO build
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release \
  -destination 'generic/platform=iOS' -archivePath .build/store-release/TafakkurAI.xcarchive archive
```

Unsigned `bundleRelease` is useful for compilation checks but is not upload-ready. Signing
and distribution archive commands require the verified developer accounts/profiles.

Before submission, inspect the final app manifest, privacy manifest in the bundle root,
entitlements, signing certificate, release-native libraries and resulting bundletool APK
alignment, then exercise a 16 KB Android device/emulator. Test fresh install/relaunch,
permission denial, Qur'an text/audio/offline cache, manual sleep + optional HealthKit,
local AI unsupported/missing-model states, four languages, large text, and VoiceOver/TalkBack.
Measure native model memory/thermal behavior on physical devices rather than a Simulator.
