# On-device AI verification — 2026-09-08

## Executed checks

- The Gradle files and Xcode project were scanned before every build. Only the documented
  Kotlin framework shell phase was present; no model-download or executable installation hook
  was introduced.
- Focused Android host tests passed, including local model behavior, chat cancellation and
  privacy races, local learning/prediction rules, progression, Quran queries/reader, profile,
  localization parity, and backend transport blocking. Log: `.build/ondevice-focused-final.log`.
- `go test ./...` passed for the backend. Log: `.build/ondevice-backend-tests.log`.
- Android debug assembly passed. Artifact:
  `androidApp/build/outputs/apk/debug/androidApp-debug.apk`. Model weights are not in this APK.
- Shared Android and iOS tests include real SQLite persistence checks on iOS: encrypted chat,
  encrypted model parameters, profile isolation, tamper rejection, pilot history upgrade,
  pagination beyond 1,000 activities, and no AI-table sync capture.
- `git diff --check` passed.
- `python3 tools/bundle_quran.py --check` verified all 6,236 exact ayahs, 114 surah counts
  and the pinned source checksum.

Testing stopped when the user requested to test independently. No additional Simulator UI,
language-switching, navigation or physical-device acceptance testing was performed after that
request. The checks above were completed before it. The final build is provided for user testing.

## Final handoff artifacts

- Android: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.
- Signed iOS Simulator app: `.build/ondevice-final-install/TafakkurAI.app`.
  The latest shared framework and Swift sources compiled. Xcode's final bundle signing hit the
  existing Desktop Finder-metadata issue; copying without metadata to an extensionless staging
  folder and signing with Xcode's generated entitlements completed successfully.
- Compilation logs: `.build/ondevice-final-xcode.log` and `.build/ondevice-handoff-xcode.log`.
  Their final Xcode status reflects the bundle-signing failure before the separate signing step.
- The installation attempt found the target Simulator shut down. It was not booted again or
  launched for testing. Install the signed app in a booted Simulator, or run the iOS Xcode target.
  A physical iPhone requires a device build with your development signing configuration.

## Existing suite failures

The final full shared run completed 468 Android tests and 491 iOS tests, with 11 failures on
each platform. Both suites remain red on the same 11 cases present in the workspace's earlier
`.build/logout-shared-tests.log` and `.build/study-all-shared-tests.log`. They are not represented
as passing checks. Current log: `.build/ondevice-all-tests-android.log`.

| Test class | Existing failing cases |
| --- | --- |
| `BalanceTest` | Gratitude/journalling social-axis calculation |
| `HabitMathTest` | Six monthly labels; clock-time bucket preference |
| `SleepMergeTest` | Three phone/watch and detail-priority merges |
| `SleepScoringTest` | Clinical efficiency thresholds |
| `SleepStatisticsTest` | Clean-week aggregation |
| `ActivityProjectionTest` | Undo should remove completed plan item |
| `JournalActivityProjectionTest` | Reflection plan dimension/date; edit/delete plan rows |

## Native verification boundary

The installed SDK is iOS 26.5 in Xcode 26.6. The Core AI branch requires Xcode 27, iOS 27,
Apple's optional CoreAILM 0.2.0 product and a valid bundled model. Its APIs were checked against
the pinned Apple sources; this environment cannot compile or execute that conditional branch.
See [the bridge setup and limits](CORE_AI_KMP.md).

The Simulator does not establish system Foundation Models availability on a supported physical
iPhone. Android generative inference likewise requires the licensed `.litertlm` package and a
supported physical device; only adapter compilation and model-independent tests ran here.
Source retrieval and local statistical training do not require either model package.

Signed Simulator encryption passed the native startup AES-GCM/Keychain probe. An unsigned
Simulator build initially failed Keychain access; the signed build, with Xcode's entitlements,
resolved it. The local signing workaround for Desktop Finder metadata is documented in
[Core AI–KMP setup](CORE_AI_KMP.md); it changes generated artifacts only.

## Device checks still required before release

- Compile the Core AI branch using Xcode 27 and execute the chosen model on iOS 27 hardware.
- Execute Android generation with the chosen model and evaluated languages.
- Measure release memory, first-token/complete-response latency, battery and thermal behavior.
- Verify device lock/unlock, key lifecycle and upgrade persistence on physical devices.
- Review model licenses/quality and the optional translation/tafsir sources before packaging them.

No full LLM fine-tuning, full-database SQLCipher migration, background training, full translated
Quran corpus, or physical-device performance benchmark is claimed by this change.
