# Quran reader reference restoration — 2026-09-08

The reader uses the reference's dark, separate ayah rows in both translation states: Arabic surah heading, numbered verse rows, play/pause and read-marker controls, and the existing pinned reciter/player panel. The navigation title includes both surah names. Scripture and translations still come from the real repository; the reference's placeholder text is not shipped.

Meanings start hidden on every new reader session, including when an older build saved a visible-translation preference. The navigation-bar translation button reveals/hides each ayah's meaning in place. Settings still select the translation edition and reciter; choosing an edition does not reveal meanings. This transient reveal state belongs to the reader ViewModel. It does not reload the surah, replace the player, change reading progress, or write a persistent preference.

Reading, read/unread marking and playback still go through the existing ViewModel and QuranProgressStore event/transaction path. The numbered badges remain numbers; the separate marker uses the existing durable read state. Audio downloads are shown in the player instead of inserting a card into the reading list. Player height remains measured separately so the last verse is reachable.

## Automated verification

- Focused Qur'an and localization tests: passed (`.build/reader-restore-focused.log`).
- Full shared run: 405 Android tests and 409 iOS Simulator tests; 11 existing failures on each platform (`.build/reader-restore-shared.log`). All failing test names exactly match `.build/quran-reader-all-shared.log`; no additional failures.
- All 116 Qur'an/localization tests pass on each platform, including regressions for explicit session reveal, reopening with an old saved preference, repeated toggling without text reload, unchanged playback and unchanged read progress.
- Existing failures: balance (1), habit math (2), sleep (5), legacy activity projection (1), legacy journal projection (2). The full test suite is not clean.
- Android, iOS Simulator and iOS device shared compilation passed.
- Backend `go test ./...`: passed (`.build/reader-restore-backend.log`).
- Seven new reader/VoiceOver keys are present in all four catalogs; localization parity passes.
- Gradle and Xcode build hooks were scanned before each build. Only the documented Kotlin framework Xcode phase remains. No hooks or dependencies were added.

## Simulator verification

- Xcode Simulator build succeeded (`.build/reader-restore-xcode.log`). Installed and launched on iPhone 17 Pro / iOS 26.4.
- The previous running app was on its old reader. Launching the updated build reaches the sign-in screen, so authenticated reader gestures, four-language layout and large-text checks are currently blocked on Simulator login. The user was asked to sign in. Build and automated state tests do not substitute for those interaction checks.
