# Android native surfaces

The Android app uses Kotlin Multiplatform shared presentation/domain/data with an Android native host. This change adds ten Android AppWidget providers and ordinary ongoing notifications. Android uses its native notification/media surfaces; it does not create a Dynamic Island overlay.

## Delivery

- Ten widget choices: Today, prayer, Qur’an continuation, habits, dhikr/adhkar, reviews due, learning goals, journal/gratitude, finance and balance.
- Cards, progress, checklist rows and command payloads come from `NativeSurfaceBridge`. Native code contains no product sample data or cross-feature writes.
- Completion controls use explicit, immutable PendingIntents into a nonexported receiver. The bridge validates account, local day and replay identity, and returns after durable source/event/outbox writes.
- MainActivity handles `tafakkur://surface/<encoded route>` on cold launch and an existing activity. URLs navigate only; they never execute completion commands.
- Koin initialization moves from MainActivity to `TafakkurApplication`, allowing receiver-only launches after process death.
- Native snapshot cache uses the existing AndroidKeyStore AES-GCM `SecureStore`, with app backup and device transfer excluded. Signed-out snapshots delete encrypted cached content, clear widget personal text/actions and cancel native session notifications. Expired, malformed, future-dated and previous-local-day snapshots never render personal content or actions.
- Native gallery, empty/error and accessibility labels have identical 32-key catalogs in English, Uzbek Latin, Uzbek Cyrillic and Russian. Rendering respects app language, system dark mode and font scale. Command targets have a minimum 48dp touch size. The balance widget renders all six dimensions in a compact grid. Other long lists show the rows that fit; tapping opens the complete feature. Short widgets preserve completion controls at 200% font size; full labels remain available to accessibility services.

## Session behavior

Focus/break and selected prayer use OS countdown chronometers, without a second-by-second service. Paused focus and breaks show their persisted remaining time in the selected app language. Focus and break sessions use distinct system notification icons. Active dhikr, adhkar or study reviews show their shared state and relevant shared command controls. Notifications use a low-importance channel, PRIVATE lock-screen visibility and a generic public version; notification permission denial leaves the in-app sessions operational.

Native notification timeouts bound private content by the shared snapshot validity and session expiry. Inexact AlarmManager alarms reconcile session-end, expiry, upcoming prayer-card transitions and day boundaries. Cached prayer cards choose their latest due transition even before a refresh finishes. Android may delay alarm delivery under Doze or battery restrictions; the countdown itself renders from the timestamp, and shared reconciliation decides elapsed completion exactly once. No exact-alarm permission, new foreground service or overlay is introduced. The launcher requests a periodic 30-minute widget refresh in addition to event-driven updates; Android controls actual background update scheduling.

## Qur’an system media

The existing Media3 service now explicitly registers its MediaSession because the shared player is controlled directly, without a bound MediaController. Media3 observes playback, publishes metadata and native transport controls, and manages foreground promotion when playback begins. The visible reader starts the service normally; it no longer creates a five-second foreground deadline while a recitation buffers. See [Media3 background playback](https://developer.android.com/media/media3/session/background-playback).

Internal stop/load transitions between ayahs retain the service; clearing the playlist lets Media3 remove the notification. Explicit release or paused task removal owns service teardown. Resuming a retained track starts a missing service again. The system player wrapper forwards play/pause to the shared audio controller, so native transport changes immediately update reader state. The native media notification opens the Qur’an route using an immutable session-activity PendingIntent.

## Build-source review

Only test dependencies (`junit` and the JVM `org.json` implementation), the platform instrumentation runner, the bootstrap comment and disabling language APK splits changed in `androidApp/build.gradle.kts`. All four native widget locales must ship because the app language can differ from the device language. The file's original immutable flag was restored after the reviewed edit.

- Original reviewed SHA-256: `f81db81b1178f17a87bb957b3442e03e2f9b220591cfac8802ee9b14c79c9304`
- Final SHA-256: `b1a9f0205843912dd9fee35ba8ff1cb67f4b35e1020fc7ca9d709fe47eaf3e89`

No executable hooks were added. Run `python3 tools/check_release_safety.py` before every build; the only allowed Xcode shell phase is the documented Kotlin framework phase.

## Verification

Source-only checks passed: all Android XML parses; four native string catalogs contain the same 32 keys; `git diff --check -- androidApp` reports no whitespace errors.

Twelve host tests cover schema parsing, all ten families, account clearing, malformed/expired snapshots, local date/timezone changes, clock rollback protection, opaque commands, unknown progress, session expiry and prayer-card transitions. The final Android media build passed all twelve tests, app/test APK assembly and lint (zero errors, 32 warnings): `.build/native-surfaces-android-media-final-build.log`.

The Android platform instrumentation runner exercises actual RemoteViews inflation for all ten families and four languages, signed-out/stale privacy, 200% font rendering, all six session notification kinds, countdown/pause/progress/public redaction, immutable PendingIntents, private command receiver and deep-link validation. Its fixtures exist only in tests and never enter the product repositories. Notification assertions wait up to three seconds for the system service to finish asynchronous post/update/cancel operations, following a reproduced immediate-read race in the original runner.

The Pixel_6 AVD boots as `emulator-5554`, running Android API 37. Project compileSdk and targetSdk are 36; minimum Android API is 29. Android Studio's bundled JDK was used. These checks do not substitute for physical-device coverage across supported Android versions or OEM background restrictions.

Actual emulator flows passed:

- Pixel Launcher lists all ten widgets; adding Today renders current shared content. Widget navigation launches the real onboarding gate after a signed-out cold start.
- Local onboarding, a real focus session, background countdown and native Pause/Resume controls work. Killing the background app process while paused and tapping Resume boots Koin from the receiver, restores the same persisted session and resumes its countdown.
- Saved Qur’an continuation opens Al-Baqarah at saved ayah 4 (and later 6), with playback paused and the selected ayah visible.
- Real recitation publishes system Media3 controls and correct surah/ayah/reciter metadata. Automatic ayah advance and system Next retain playback and the native session. System Pause changes the reader's current-ayah and global controls to Play.
- Paused app task 31 was removed with `adb shell am stack remove 31`; the service then disappeared while app PID 6147 remained. A warm reopen took 982ms, restored saved ayah 6, and Play created a new media foreground service in the same process. Background playback then automatically advanced to ayah 7. The PID-filtered crash buffer was empty after these checks.

Evidence under `.build/native-surfaces-android/`: `gallery.png`, widget fixture PNGs, `media-paused-ui.txt`, `services-after-dismiss.txt`, `services-resumed-after-dismiss.txt`, `media-resumed-after-dismiss.txt`, `media-final-after-advance.txt`, `quran-media-final.png` and `media-final-crash-log.txt`. The prior foreground-start crash was reproduced and preserved separately as `quran-crash-before-fix.txt` before the lifecycle repair.
