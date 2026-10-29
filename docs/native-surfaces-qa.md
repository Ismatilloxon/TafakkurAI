# Native surfaces QA

Latest independent audit: 2026-10-14 (Asia/Tashkent). Original verification: 2026-10-13. Scope: the user's ten widget families, focus and break countdowns, selected-prayer countdown, dhikr/adhkar and study sessions, focus Dynamic Island presentation, and Qur'an system media playback. Android equivalents are native app widgets, ongoing notifications, and its system media session.

This report distinguishes independently run checks from pending platform verification. Source inspection alone is not a runtime pass.

## Current audit of all 17 requested functions

All 17 functions have production implementation paths. That establishes implementation coverage; it does not establish a complete end-to-end pass on both platforms. The table records the inspected wiring and remaining feature-specific verification. All widget data below originates in `SurfaceSnapshotFactory`; commands go through `SurfaceCommandHandler` and the owning feature's durable event path.

| # | Requested function | Inspected implementation and evidence | Remaining verification |
| --- | --- | --- | --- |
| 1 | Today's plan and completion | Source tasks plus event-projected plan rows; versioned task completion. Preserved SQLite regressions verify replay, rollback, date/account checks and same/backward-clock ordering. | Actual native widget completion and cross-feature read-model changes on iOS; complete live Android source workflow. |
| 2 | Next prayer and tracking | Location-derived or cached real times; scheduled next-prayer card transitions; only elapsed prayers can be explicitly marked; jamaat preserved. | Suspended real widget transition and native tracking controls on both platforms. |
| 3 | Continue Qur'an | Saved surah route plus reader-selected ayah restoration and initial scroll. Android retained saved-ayah runtime evidence exists. | Current iOS native widget tap to saved late ayah and relaunch. |
| 4 | Habit checklist and streak | Today's active scheduled habits, real daily completion entries and computed streak; replay-safe completion. | Actual native completion and streak refresh across a day boundary. |
| 5 | Dhikr count and adhkar progress | Persisted selected count/target and all adhkar category totals; direct +1 uses source revision and receipt. | Current native +1, reset, daily rollover, and native adhkar source-progress update. |
| 6 | Flashcards and hifz reviews due | SQL due decks excluding ignored flashcards, due-only review routes, Hifz source stats. The initial fresh-card aggregation defect (NS-QA-14) is fixed; current source snapshot coverage verifies new Hifz cards remain separate from due reviews. | Fresh native build/test result and actual native route to review queue. |
| 7 | Active learning goal progress | Real Islamic study category progress and exact-surah Qur'an goals; completed goals filtered out. These are the current persisted goal types; no independent book/course goal store exists. | Source study/reading action followed by live widget progress refresh and correct exact-scope route. |
| 8 | Gratitude/journal shortcut | Navigation-only gratitude and journal links; cache contains no entry text. | Native shortcut lands in editable entry screen; saving drives ordinary connected activity projections. |
| 9 | Budget/spending/savings | Real monthly category budgets/spending and savings goals; account-scoped detail consent defaults off; empty/error/privacy states. | Consent on/off, real values and logout clearing from visible widget on each platform. |
| 10 | Six-dimensional daily balance | Shared calculator returns spiritual, physical, social, educational, financial and productivity values; unknown remains untracked. SQLite six-dimension regression passed in preserved XML. iOS home widget has a six-cell grid. Android now has a dedicated six-cell grid with compact and large-font layouts; current framework assertions are pending the coordinated rerun. | Fresh Android default/compact size visibility and native activity-driven refresh. |
| 11 | Focus countdown pause/resume | Account-scoped persisted deadlines and exact millisecond pause state; durable revision controls. Actual iOS XCTest exercises in-app Start/Pause/Resume; Android retained process-death evidence exists. | Current native App Intent/notification actions, suspension and deadline settlement. |
| 12 | Focus break countdown | Same durable timer repository, five-minute break kind, distinct native icon/title and countdown. | Actual native break, pause/resume, deadline and cancel. |
| 13 | Selected-prayer countdown | Explicit selected upcoming prayer, bounded lifetime, generation permits restart, deadline never marks prayer complete. | Native start/end/restart and elapsed boundary on each platform. |
| 14 | Active dhikr/adhkar session | Explicit user start, durable progress, two-hour bound and midnight cap; native dhikr +1 and end controls; adhkar progress updates from source actions. | Current native progress, relaunch, finish, midnight and stale-action removal. |
| 15 | Flashcard/study review progress | Resumable source-scoped queue/checkpoint with grading committed atomically; native cache holds progress and route, not answers. | Native progress/route plus actual grading and restore after process death. |
| 16 | Focus icon and remaining time | iOS compact-leading/minimal icon, compact/expanded countdown; Android notification icon and OS chronometer. | Assert the actual Island compact/minimal/expanded view on a supported iPhone. |
| 17 | Qur'an system Now Playing | iOS AVPlayer, playback audio session, MPNowPlayingInfoCenter and remote transport; Android registered Media3 session and native media controls. Retained Android source workflow evidence exists. | Current iOS real audio/background/remote transport and four-language metadata; physical-device interruption behavior. |

### Independently inspected current evidence

- Preserved full regression XML contains Android host **595 tests / 96 suites** and iOS **648 tests / 105 suites**, with zero failures, errors or skips. The iOS set includes 17 command, 11 persistence and six timer arithmetic cases. These are prior 2026-10-13 results, not a fresh execution of the current edited sources.
- Latest narrow XML contains 13 Android shared contract/timer tests, 28 iOS command/persistence tests, and 12 Android app snapshot tests; all passed. `.build/native-surfaces/final-surface-checks.log` records a successful shared/native assembly and Android lint run after the prayer bound change.
- `build/native-surfaces-uitest-focus.log` and `build/native-surfaces-uitest-activity.log` each contain one passed production-app XCTest. Inspected accessibility output proves focus UI with a live remaining time and Pause control after Start/Pause/Resume. The SpringBoard capture has no assertion or readable focus activity content proving Live Activity/Island placement; it must not be described as a Dynamic Island pass.
- `build/native-surfaces-hosttest.log` failed before tests ran: `Could not find test host ... TEST_HOST evaluates to ... TafakkurAI.app/TafakkurAI`. App Intent lifecycle and App Group cache assertions in that target therefore had no runtime result in the preserved run.
- `.build/native-surfaces-android-media-final-build.log` records **BUILD SUCCESSFUL**. The corresponding `...-instrumentation.log` ends **FAIL after 520 assertions**, `NoSuchElementException` at the notification check. An older 535-assertion pass cannot replace this newer failed run. The current source waits for asynchronous system notification state; a fresh run is pending.
- Fresh independent source checks on 2026-10-14: all 45 Android XML files parse; native catalog key parity passes for iOS (30 keys in each of four locales) and Android (32 keys in each of four locales); host/extension Info.plists and entitlements pass `plutil -lint`.
- The fresh prebuild safety gate initially blocked on an unexpected main-project shell phase. The integration owner removed it without execution and preserved the source evidence in `.build/native-surfaces-current/unsafe-main-project.pbxproj.txt`. The iOS owner also removed an unexpected test-project build rule and settings, preserved evidence, and expanded the gate to cover all Xcode projects. No QA compilation ran while the gate was blocked. After repair, both `python3 tools/check_release_safety.py` and `python3 scripts/check_build_hooks.py` independently passed before the isolated Swift compilation below.
- Fresh independent compilation and execution: `xcrun swiftc iosApp/NativeSurfaces/SurfaceSnapshot.swift iosApp/Tests/NativeSurfaceModelChecks.swift -o .build/native-surfaces-current/qa-swift-model-checks`, then run the binary: **passed**. New cases reject future-generated data, yesterday's civil date before epoch expiry, and UTC-to-UTC+5 moves into tomorrow; existing cases verify exact expiry, prayer transitions, intact commands, payload bounds and all ten routes. Percent clipping and accessible paused minutes/seconds are also asserted. This verifies the NS-QA-13 model correction; actual suspended-widget timezone changes remain a platform interaction check.
- A coordinated focused Gradle attempt after the source fixes reached `:shared:compileAndroidMain` but failed in Kotlin `BuildToolsApiCompilationWork` without a source diagnostic in the captured log (`.build/native-surfaces-current/focused-shared.log`). It is recorded as a failed verification attempt; no Android/iOS platform pass is inferred from it.

### New findings from the 2026-10-14 audit

**NS-QA-13 — iOS accepts old-day/future-generated cached snapshots (P2, corrected).** Reproduce by generating a fresh signed-in snapshot, changing timezone to the next civil day or rolling the clock backward, then asking the extension to render before the old epoch expiry. Expected: private content and invalid day commands are hidden. Initial actual behavior: `SurfaceSnapshot.isUsable` checked epoch expiry only, while the shared command dispatcher rejected the visible old-day actions. Android already checks local date and generation time. The iOS owner added Gregorian date/timezone and positive/future-generation validation plus focused model cases; independently compiled current model execution passed. Native suspended-widget timezone interaction remains unverified.

**NS-QA-14 — fresh Hifz ayahs presented as overdue reviews (P2, corrected).** Reproduce by adding an unreviewed surah with no learned ayahs currently due. Initial code used `hifz.due + hifz.fresh` for labels formatted as “due”. The source now reports due-only Hifz counts; fresh items remain governed by `HifzPlanner`. `NativeSurfaceSnapshotPersistenceTest.freshHifzDoesNotBecomeAnOverdueReviewAndRealGradesChangeTheWidget` verifies a real SQLite source: three fresh ayahs produce Hifz due 0, then a graded ayah becomes due after its schedule. Fresh platform execution is pending the coordinated build.

**NS-QA-15 — Android default Balance widget showed a subset (P2, corrected).** Initial generic rows fit only two of six dimensions at the default 250dp height. Android now uses a dedicated two-column/three-row grid (and a compact three-column layout) with per-cell accessibility labels and route actions. The expanded instrumentation assertions cover six cells at default/compact and 200% font configurations; a fresh coordinated run is pending.

## Acceptance and test plan

| Area | Required checks |
| --- | --- |
| All ten widgets | Real persisted source values, empty and signed-out state, no invented finance/balance/health data, correct routes, four languages, usable targets and large text |
| Today's plan | Complete a current task; repeat delivery; delete/reschedule task before delivery; verify source row, immutable event, plan completion and no repeated reward |
| Prayer | Real schedule or honest unavailable state; next-prayer transition while app is suspended; future prayer cannot be completed; explicit completion preserves existing jamaat; countdown expiry does not record prayer |
| Qur'an | Saved surah/ayah route; tap restores position; actual audio continues in background with system Now Playing controls |
| Habits | Current scheduled habit only; repeat completion does not duplicate event or daily entry; streak sourced from real entries |
| Dhikr/adhkar | Current count, daily boundary, target completion, new action after count reset, repeated delivery, exact source/session rollback |
| Reviews and learning | Due counts and exact source routes; persistent queue/checkpoint after relaunch; no answer text in native session cache; no extra completion reward |
| Journal and finance | Journal shortcuts contain no entry content; finance details hidden by default and account scoped opt-in; signed-out/stale view removes values and controls |
| Balance | All six dimensions, unknown for untracked activity; record activity and confirm real projection |
| Focus/break | Deadline survives suspend/relaunch, precise pause/resume, zero-elapsed rapid controls, version checks, cancel does not complete, expiry awards once at the actual deadline |
| Authentication | Cross-account and wrong-day commands fail; logout clears caches/notifications/activities; malformed commands and links fail closed |
| Platform differences | iOS WidgetKit gallery/Lock Screen/Island and App Intent cold start; Android launcher resize, permission denial, background notification actions, process death, clock/date changes |

## Independently executed checks

- Inspected Gradle and Xcode executable hooks before builds: only the documented `:shared:embedAndSignAppleFrameworkForXcode` Xcode phase was present. No download/execute hook found.
- `cd backend && go test ./...`: passed (including cached package results).
- `cd backend && go test -race ./...`: passed. PostgreSQL integration package completed in 16.725 seconds.
- `cd backend && go vet ./...`: passed.
- Inspected structured output of `go test -json ./internal/integration`: 17 test cases passed, zero skipped and zero failed. Includes task/study semantic idempotency, disjoint offline study, account deletion rollback/replay, auth ownership and session revocation.
- Independently compiled and executed `iosApp/Tests/NativeSurfaceModelChecks.swift` with `SurfaceSnapshot.swift`: passed. Checks include expiry, scheduled prayer-card transitions, account/command checks, private/signed-out state, payload bounds and all ten widget routes. Binary: `.build/native-surfaces/qa-swift-model-checks`.
- Inspected Android instrumentation source and actual output `.build/native-surfaces-android-final-instrumentation.log`: 535 framework assertions passed across ten widget families and four locales, stale/signed-out content removal, 200% font configuration, notifications and immutable intents. These use test-only presentation fixtures; they are not evidence of every feature's live source projection.
- Inspected Android widget and focus-notification screenshots in `.build/native-surfaces-android/`. Rendered text/actions are visible. The widget screenshot is explicitly a test fixture. Interactive execution was performed by the Android owner, not by this QA agent.
- Independently parsed XML from the complete shared run recorded in `.build/native-surfaces/full-shared.log`: Android host 595 tests across 96 suites; iOS 646 tests across 105 suites; zero failures, errors or skips. Both platforms include all seven contract cases. iOS includes 15 command regressions, 11 session persistence cases and six session arithmetic cases. The subsequently added six-dimension balance case was absent from this compilation and needs the final rerun.
- Final regression XML independently verified from `.build/native-surfaces/final-regression.log`: Android host 595 tests/96 suites and iOS 648 tests/105 suites, zero failures/errors/skips. All 17 `NativeSurfaceCommandTest` cases passed, including six-dimension balance, same-clock task completion and backward-clock ordering/deletion. The integration owner subsequently aligned the prayer-follow maximum with the repository's 7h59m bound; that small final source change requires its final build/check.

## Focused coverage added by QA

`shared/src/commonTest/kotlin/com/example/tafakkurai/surfaces/NativeSurfaceContractTest.kt` covers:

- Account/civil-date command validation, malformed UUID and payload boundaries.
- All allowed source navigation routes and exact study scope.
- External, malformed and mutating URL rejection.
- Encoded route handling through the actual bridge.
- Stable command identity separation by account/date/revision.
- Empty signed-out serialization.

`shared/src/iosTest/kotlin/com/example/tafakkurai/surfaces/NativeSurfaceCommandTest.kt` uses real in-memory SQLite, actual feature stores, `ActivityLog`, integration coordinator, sessions and an isolated Koin container. It covers:

- Task receipt replay, conflicting reuse, account/date/revision rejection, removed/other-day tasks.
- Six actual balance dimensions; empty productivity/physical/financial are unknown; an uncompleted task contributes no completed work; replayed task completion contributes once; undo removes the productivity input.
- Source-event failure and receipt failure: source row, published event and receipt roll back together; later retry succeeds once.
- Habit source completion and one immutable completion event.
- Pause/resume/cancel with exact remaining milliseconds and no early completion award.
- Rapid repeated controls with no elapsed time and rejection of previously issued stale controls.
- Dhikr increment/reset/new command, delayed old replay, and transactional session/count rollback.
- Prayer countdown/future-completion rejection, deadline non-completion, explicit completion idempotency and jamaat preservation.
- Ended selected-prayer countdown can start again with a new source generation; delayed original start remains a no-op.

Shared test execution is coordinated by the parent to avoid concurrent Gradle writes. Fifteen command tests passed in the first complete suite. The subsequent 16-case run exposed NS-QA-12 below; the six-dimension balance case itself passed. The final 17-case rerun passed and verifies the monotonic task ordering fix.

## Defects found during independent review

### NS-QA-01: iOS activity outlives shared progress session (P2)

Reproduction: start a dhikr/review session, background the app, and cross its two-hour shared expiry without relaunching. Expected: activity becomes stale and removes commands at the shared deadline. Actual initial implementation: Swift ignored `expiresAtMs` and used an eight-hour deadline, leaving progress/actions displayed longer than the valid source session.

Evidence: initial `SurfaceSession` Swift model and `NativeSurfaceCoordinator.content(for:)`; shared `SurfaceSessionRepository.PROGRESS_LIFETIME_MS`. Fixed in source; independently executed native model expiry checks passed. Actual prolonged-suspension UI remains unverified.

### NS-QA-02: next-prayer widget keeps elapsed prayer (P2)

Reproduction: add Prayer widget, leave the app suspended, cross the next prayer time without starting a selected-prayer session. Expected: next prayer and available tracking actions advance. Actual initial implementation: snapshot text stayed static until app refresh or up to six-hour snapshot expiry; native refresh schedules included no prayer transition.

Evidence: initial `SurfaceSnapshotFactory`, iOS timeline provider, Android refresh scheduling. Fixed in source: scheduled card updates contain next-prayer subtitle, rows and actions together; native timeline/renderers apply transitions. Independent Swift exact-boundary model test passed. A real widget time transition remains to be exercised.

### NS-QA-03: dhikr +1 stops working after reset (P2)

Reproduction: widget increment from 0 to 1, reset count to 0 in app, tap +1 on refreshed widget. Expected: count becomes 1. Actual initial implementation: regenerated command reused the first delivery ID; receipt returned success without incrementing.

Evidence: deterministic action signature contained only count and selected dhikr. Fixed: command value and identity include latest durable dhikr activity revision. SQLite regression `freshDhikrCommandAfterResetDoesNotReuseAnEarlierReceipt` passed.

### NS-QA-04: cached prayer completion downgrades jamaat (P2)

Reproduction: keep cached widget completion action, mark that prayer as jamaat in app, then deliver the cached action. Expected: existing completion is preserved. Actual initial implementation: unconditionally writing ONTIME replaced JAMAAT and created another event.

Evidence: `SurfaceCommandHandler` prayer branch. Fixed: already completed prayer is an accepted no-op. SQLite regression `cachedPrayerCompletionPreservesExistingJamaatRecord` passed.

### NS-QA-05: rapid pause/resume reuses native resume command (P2)

Reproduction: focus session, pause/resume, then pause/resume again before a full second elapses (or with an unchanged test clock). Expected: both resume actions work. Actual initial implementation: command state used rounded seconds; paused states had identical `paused:null:1500` signatures, so the second resume hit the old receipt and left the timer paused.

Evidence: `SurfaceSnapshotFactory` state version originally used `remainingSeconds`. Fixed: durable session revision plus exact milliseconds; reject unmatched state versions. SQLite regressions `rapidPauseResumeCyclesUseFreshCommandsEvenWithoutClockAdvancing` and `unexecutedStaleControlCannotMutateNewerSessionState` passed.

### NS-QA-06: iOS controls survive midnight after their command date expires (P2)

Reproduction: start dhikr/adhkar at 23:50, suspend app, leave activity visible past midnight. Expected: daily progress session stops at the day boundary and controls do not advertise commands that the dispatcher will reject. Actual initial implementation: iOS content expiry only used session lifetime; date-limited commands could remain visible until two-hour expiry. Android already capped notification expiry by snapshot validity.

Evidence: command local-date gate; `DhikrStore.reload` and `AdhkarStore.reload` daily session cancellation; iOS content stale-date calculation. Fixed in source: shared dhikr/adhkar projection expiry is capped at the next local midnight and iOS `content(for:validUntilMs:)` caps stale date by snapshot validity. Native midnight interaction remains unverified.

### NS-QA-07: ended prayer countdown cannot restart (P2, found by integration owner)

Reproduction: start the selected prayer countdown, end it, then start that same upcoming prayer again. Expected: a new bounded countdown starts. Actual initial implementation: command identity included only target timestamp, so its previous receipt prevented restarting. Fixed: account-scoped durable session generation included in start command. SQLite regression `selectedPrayerCountdownCanRestartAfterExplicitEnd` passed.

### NS-QA-08: Continue Qur'an opens the beginning of the surah (P2)

Reproduction: save a late ayah in a long surah, leave the reader, open the Continue Qur'an widget without audio playing. Expected: saved ayah is brought into view. Actual initial implementation: the ViewModel restored selected ayah but the list always began at index zero; its only scroll effect required active audio.

Evidence: `AyahReaderScreen` initially only scrolled for `playingAyah`. Fix under review: once-per-reader scroll restores selected position when rows load and preserves subsequent manual scrolling. Native interaction remains pending.

### NS-QA-09: Android media service lacks registered session (P1, found by Android owner)

The Android owner reported a native playback crash caused by starting a foreground service before a media notification could be promoted. The app controls a shared ExoPlayer directly rather than binding a MediaController, so relying only on `onGetSession` left the session unregistered with MediaSessionService. QA independently reviewed the correction: explicitly register `addSession` in service creation, start from the visible app, and let Media3 promote when playback begins. A retained service avoids repeated startup for each ayah. Final playback/background/transport runtime verification is owned by the Android engineer.

### NS-QA-10: retained audio resumes without restarting dismissed media service (P2)

Reproduction: pause recitation, dismiss the app task (service stops while preserving the app-scoped player), reopen in the same process, then resume the already loaded track. Expected: native media controls and foreground service resume. Actual initial implementation: service start happened only in `load`, whereas resume called only `player.play`.

Evidence: `QuranPlaybackService.onTaskRemoved` and `AndroidAyahAudioPlayer.play`. Fixed in source: guarded service startup also occurs in `play`. Final paused-dismissed-resume runtime verification is pending. Separately verify notification transport changes are reflected in the shared reader state.

### NS-QA-11: Android system pause leaves reader playing state (P2)

Reproduction: play recitation, pause from the native media controls, then return to the reader. Expected: reader shows Play/paused state. Actual: the Android owner reproduced a paused media session while the reader still offered Pause. QA flagged the adapter's reason filter: local media session transport can use USER_REQUEST rather than REMOTE. Source fix explicitly forwards MediaSession wrapper play/pause/setPlayWhenReady through the existing external-control callback. Final runtime verification remains with the Android owner.

### NS-QA-12: task completion can lose to creation in plan projection (P2)

Reproduction: create and complete a task while the clock has the same millisecond value, or move the clock backward before completion. Expected: source row and Today's plan both show completed. Actual: source row completed while event projection selected the creation event, because equal timestamps were resolved by random event ID. The final suite reproduced this in `taskCompletionReplaysOnceAndCreatesConnectedPlanState`, after a prior run happened to pass.

Evidence: `.build/native-surfaces/final-verification.log` and command test XML (16 cases, one failure at the plan assertion; the new balance case passed). QA applied a coordinated narrow fix: task completion/deletion timestamps advance beyond the previous source row timestamp, and task activity events explicitly use that timestamp. Added `taskSourceAndProjectionStayOrderedWithRepeatedAndBackwardClock`; kept the original fixed-clock test unchanged. Both passed in the final 17-case/648-case iOS run.

## Pending evidence and limits

- Final prayer-follow boundary build/check and Android platform media/instrumentation verification after their last changes. Full common/iOS command suites have passed as recorded above.
- Independent iOS Simulator interaction was attempted through the approved CUA tool. Exact blocker: “The Mac is locked and automatic unlock could not unlock it. Ask the user to unlock the Mac manually before continuing.” No bypass was attempted. Widget placement, App Intent tap behavior, Live Activity/Island gestures, visible logout clearing and iOS Now Playing interactions remain unverified until the Mac is unlocked.
- Android final rebuild/instrumentation must follow the final shared changes. Fixture rendering is distinct from a live user workflow.
- Physical-device background audio, lock/unlock privacy, Always On Display, Dynamic Island placement, Doze/battery scheduling and prolonged suspend behavior cannot be certified by model/unit tests. The OS controls placement and scheduling.
- No production account data was needed for these tests. New QA fixtures remain test-only.
