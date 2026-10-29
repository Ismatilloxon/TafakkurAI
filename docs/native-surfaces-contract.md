# Native widgets and ongoing activities contract

Scope: the user's selected ten widget families, focus/break, selected prayer countdown, dhikr/adhkar and study review sessions; native Quran media controls. Android uses app widgets and ongoing notifications (Dynamic Island is an Apple system surface). Every command uses the feature source of truth and ActivityEvent, with account/date checks and replay safety. Native surfaces never own parallel product data.

## Shared JSON snapshot, schemaVersion 1

Root fields: `schemaVersion: Int`, `userId: String`, `localDate: String`, `language: String` (en, uz-Latn, uz-Cyrl, ru), `generatedAtMs: Long`, `validUntilMs: Long`, `signedIn: Boolean`, `cards: [Card]`, `sessions: [Session]`, `strings: {String:String}`. Empty signed-out snapshot clears every private cached surface.

Card: `kind`, `title`, `subtitle`, `detail`, `route` strings; `progress: Double?`; `items: [Item]`; `actions: [Action]`; `updates: [CardUpdate]` (default empty). Kinds: today, prayer, quran, habits, dhikr, reviews, learning, journal, finance, balance.
CardUpdate: `atMs: Long`, `subtitle: String`, `items: [Item]`, `actions: [Action]`. Apply the latest update at or before the presentation time. Prayer transitions are scheduled in WidgetKit timelines and Android alarms so the next prayer advances while the app is suspended.
Item: `id`, `title`, `subtitle`, `route` strings; `completed: Boolean`; `action: Action?`.
Action: `title: String`, `command: String` (JSON command), `symbol: String` (semantic: check, play, pause, stop, plus).
Session: `id`, `kind` (focus, break, prayer, dhikr, adhkar, review), `title`, `subtitle`, `route`, `status` (running, paused, completed) strings; `startedAtMs: Long`, `endsAtMs: Long?`, `expiresAtMs: Long`, `remainingSeconds: Int`, `completed: Int`, `total: Int`, `actions: [Action]`. Expiry bounds progress-session presentation and controls; daily dhikr/adhkar also expire at midnight.
Command JSON: `id: String` UUID, `userId: String`, `localDate: String`, `name: String`, `entityId: String` (default empty), `value: String` (default empty). Names: task_complete, habit_complete, prayer_complete, dhikr_increment, session_pause, session_resume, session_end, focus_start, break_start, prayer_start. Action payloads are issued by shared code. Platform code treats them as opaque; no mutation via URL.

## Shared bridge

`com.example.tafakkurai.surfaces.NativeSurfaceBridge` Kotlin object exports `installPublisher(publisher: (String) -> Unit)`, `snapshotJson(): String`, `handleCommand(commandJson: String): Boolean`, `openUrl(url: String)`, `refresh()`. Root owns bridge, shared snapshot, command dispatch and navigation. Calls must execute on main thread after Koin bootstrap. Publisher receives current snapshot and later changes. Commands must reject another account or stale local date.

Navigation URL: `tafakkur://surface/<route>`; route is a single encoded path token (e.g. today, prayer, quran, habits, dhikr, adhkar, hifz, learn, journal, gratitude, finance, balance, focus). Deep links open destinations only; actions use command dispatcher.

Session controls contain a durable revision and exact millisecond state version. Repeated delivery is a no-op, while an unexecuted older control cannot mutate newer state. A per-account session generation makes a selected-prayer countdown restartable after ending it. Dhikr increment identity includes the latest source activity revision, allowing a fresh increment after a reset without accepting an old increment twice. Explicit prayer completion preserves an existing jamaat mark.

## Platform delivery

iOS: WidgetKit extension with ten widget choices and accessory sizes where useful, shared App Group snapshot, App Intents, ActivityKit / Dynamic Island. Swift native host installs publisher after shared bootstrap and executes commands in app process. Keep personal titles and financial values privacy-sensitive; no private preview data. Localized catalog for gallery/loading/empty/error labels in four languages. Ensure no placeholder runtime data.

Android: ten AppWidget providers backed by shared snapshot; RemoteViews accessible text/actions, ongoing notification with chronometer and pause/resume/finish; existing Media3 Quran player retained. Native bootstrap supports process death. Do not request a fake overlay or emulate Dynamic Island. Refresh on relevant events/date change; avoid frequent background polling. Explicit pending intents and nonexported command entry points.

## Session ownership

Shared session implementer owns `surfaces/session/`, focus UI, dhikr/adhkar session controls and flashcard/study session lifecycle. Root owns snapshots, bridge, SharedModule registration, App routing, shared surface strings. iOS implementer owns iosApp and iosMain bootstrap; Android implementer owns androidApp. Do not revert existing unrelated edits.

## Acceptance

Real data in all ten widgets; empty/signed-out/stale states; direct task/habit/prayer completion and session controls with replay safety; navigation lands correctly; focus survives background/relaunch using timestamps; only explicit prayer completion; user-initiated bounded dhikr/adhkar/review activities; account logout removes private surfaces; localization parity; focused tests then full shared/backend tests; Android build/emulator where available; iOS build and Simulator exercise. Scan all Gradle/Xcode executable hooks before every build.
