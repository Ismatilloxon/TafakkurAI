# Durable sessions for native surfaces

The application is Kotlin Multiplatform with Compose screens and platform-specific native surfaces. `SurfaceSessionRepository` is the shared source for focus, break, selected-prayer, dhikr, adhkar, and review sessions. The platform adapters project this state into iOS Live Activities / Dynamic Island or Android ongoing notifications.

## Persistence and lifecycle

- Session rows live in `nativeSurfaceState` under `session:<user>:v1`. This device-only table is excluded from synchronization. Blank accounts cannot start or mutate sessions, and every command rechecks the attached account.
- Source actions and their immutable `ActivityEvent` still use the ordinary synchronized feature stores. Local timer controls append events atomically with the durable session state.
- A focus timer is a persisted deadline, duration, and remaining milliseconds when paused. Rendering ticks own no timer progress. Pause retains fractional seconds; resume moves the deadline. Repeated pause/resume cannot extend it a second time.
- Each actual state mutation advances a durable revision. Native controls include this revision and exact millisecond state, preventing rapid pause/resume cycles from reusing a receipt and preventing older controls from changing a newer state. A per-account generation also advances when sessions are removed, allowing a fresh selected-prayer countdown after cancellation.
- Focus and break share one active slot. Starting a different phase cancels the old phase without completing it. Work lasts 25 minutes; a break lasts 5 minutes. Pauses cannot extend the total lifetime beyond 7 hours 59 minutes or shorten the work required for a completion.
- A completed focus/break uses its session UUID as the completion event ID. Relaunch settles an overdue timer at its actual scheduled end, once. The stored IANA timezone and platform calendar derive the local date at that instant, including DST.
- A selected prayer countdown accepts only a future prayer within the bounded lifetime. Its deadline changes only display state; it never marks prayer or grants completion rewards.
- Progress sessions last at most two hours. Dhikr/adhkar sessions start with an explicit screen control, end on request or target completion, and stop when their recorded local day changes. Dhikr progress refers to a bounded target within the real daily count. Existing source writes update active progress in the same SQL transaction.
- Completed sessions remain locally available for at most an hour to render completion; the platform chooses immediate dismissal or a brief completion state. Invalid/expired source state is not advertised as active.

## Study restoration

Flashcard checkpoints persist the exact ordered card IDs, repeated `Again` entries, current index, rating history, and current question direction. No card text is copied into the surface table. Reopening the session resolves current card records, preserves the queue, and reveals no answer by default. Removed or ignored cards invalidate the checkpoint. Grading and the new checkpoint commit together; a failed source write advances neither. Refreshed card records also prevent a repeated `Again` grade from using an obsolete FSRS schedule.

Islamic study checkpoints persist the selected catalog scope, remaining queue, index, completed count, and session date. A category deep link restores the actual current item. Each grade and checkpoint commit together through the existing study repository; that repository now publishes after the outermost transaction commits or rolls back. A native cancellation clears the corresponding active in-app session.

Session navigation routes are `focus`, `prayer`, `dhikr`, `adhkar`, `review:<deckId>:<filter>:<direction>`, and `study:<kind>:<category>`. Controls use the shared command dispatcher; URLs only navigate.

## Verification coverage

`ActiveSurfaceSessionTest` covers background deadline arithmetic, pause precision, replay-safe pause/resume, lifetime limits, backward clock changes, and prayer behavior. `SurfaceSessionPersistenceTest` covers database relaunch, exact completion identity/timezone/date, account isolation, cancellation, prayer non-completion, progress restoration, atomic rollback, failed completion retry, and named-zone date conversion. The root integration task runs these alongside the existing study tests, shared/backend suites, and native checks and records their exact results.
