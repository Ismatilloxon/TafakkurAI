# Independent store release QA

Audit date: **2026-10-13, Asia/Tashkent**. Scope: the public Android/iOS candidate
with login and backend sync, approved privacy/help and account deletion, phone
login removed, Chat Back retained/added, and the existing backend hosted on Oracle
Cloud. Oracle is an infrastructure choice, not a UI feature.

This audit performed **source review and read-only log collection only**. It did
not build, install, launch, run tests, change code or contact production APIs.
No UI smoke scenario below has been executed by this QA agent. A 200 health check,
a 401 boundary response, a rendered static screen, or a unit-test pass does not
prove a functional user flow.

## Evidence and current states

| State | Evidence at the QA snapshot | Limits |
| --- | --- | --- |
| Source implementation | Account deletion gateway, durable secure recovery attempt, app recovery gate, HTTP quarantine, sync pause, server deletion/cancellation transactions and cleanup workers exist. | Source review only; final candidate may change after this snapshot. |
| Backend tests | [Current root backend log](../.build/store-release-backend-tests.log) contains `ok` for the listed packages including account and integration. [Deletion-focused log](../.build/store-release/backend-deletion-focused.log) contains account/auth/media/user/server passes. | Root must attach command/exit/candidate provenance. Integration helpers can skip when PostgreSQL is absent; nonverbose package `ok` cannot prove database cases executed. |
| Shared tests | [Focused shared log](../.build/store-release-focused-shared.log) existed but had no successful completion when reviewed. | Root owns final outcome; no pass inferred from a running task. |
| Native builds / signed artifacts | No accepted candidate archive/AAB evidence collected by this QA agent. | Build owner reports recurring unauthorized Xcode phases/rules and an unresolved host-integrity gate. A fresh guard pass cannot establish a trustworthy host. |
| UI / device / live authenticated flows | **Not run**. No screenshots, recordings, authenticated API traces or on-device evidence for this candidate. | Native UI verification remains blocked; do not substitute source assumptions. |
| Upload / review / publish / deployment | **Not established** by this audit. | An existing live Oracle backend does not prove deployment of these migrations/features. |

Older `backend-all.log` / `backend-race.log` records are useful history but must not
be silently reused to validate later account/deletion changes. Root updates final
evidence in the work ledger and artifact index after the candidate stops changing.

## Source review findings

| ID | Finding / trigger | Evidence and disposition |
| --- | --- | --- |
| QA-01 | A persisted token for account B alongside local DB owner A could previously open/capture A's data on cold launch. | **Source fix now present:** `App.kt:156` checks owner before attach; `App.kt:204` quarantines mismatched cached credentials before seeding the authenticated shell. `LocalAuthenticatedAccountPreparer` requires explicit replacement consent for another/unknown owner. Runtime and failure-injection verification pending. |
| QA-02 | Pending deletion previously risked normal navigation, refresh or sync after a relaunch. | **Source controls present:** App-level `deletionPending` recovery destination; lifecycle guards; `HttpClientFactory` allows only the explicit original-credential DELETE/status/cancel protocol; `SyncEngine.pauseForAccountDeletion()` drains the sync mutex and detaches without discarding rows. Secure-store corruption fails closed. Verify all media/background side channels independently. |
| QA-03 | An uncertain deletion attempt retained while offline beyond original JWT expiry + 7 days can leave no usable retry/status/cancel credential and no acknowledgement path. | **Reported P1; fix/verification pending:** `auth/deletion.go` bounds receipt-token exception to seven days; client freezes original JWT/key. Need authenticated same-owner recovery with a server fence. Never clear uncertain deletion or wipe retained local work merely because an HTTP request failed. Test offline 8+ days. |
| QA-04 | Direct gratitude/sleep mutations do not visibly append/project the required ActivityEvent atomically. Quran grade writes source and awards XP separately. | **Reported P1; fix/verification pending:** `gratitude/service.go Create -> repo.Upsert`, `sleep/service.go Upsert -> repo.Upsert`, `quran/quran.go grade -> svc.Grade then gamify.AwardOnce`. A separate generic-sync path does not clear these API-path invariants. Require transaction rollback/replay/projection tests before public release. |
| QA-05 | Online sync copies sensitive source records, not only minimized ActivityEvent counters. | **Disclosure/consent gate:** `SyncSchema` excludes local AI/source/photo caches but syncs other primary-key tables; `SyncPayload.materialize` includes all columns. Journal body, HealthKit sleep segments/vitals/notes, finance and manual social names/notes can leave the device. Avatar uploads are a separate path. Use the exact [data inventory](STORE_REQUIREMENTS.md), not a blanket “device only” claim. |
| QA-06 | Acknowledging a receipt while external cleanup is pending wipes local credentials and the preserved deletion attempt. Only a nonsecret historical receipt remains. | **UX/operations risk:** `AccountDeletionData.acknowledgeAndWipe`. Backend jobs continue, but the current UI cannot poll that token-bound receipt afterward. Ensure copy makes this clear, provide a usable follow-up/support mechanism, and monitor failed external cleanup. Do not call pending cleanup fully complete. |
| QA-07 | Current online switch also exposes public Thoughts; generative responses have no located report action; configured legal links are still optional/absent. | **User decision / configuration gates:** `App.kt` Thoughts branch, `Coach.kt`, `TfPublicLegalLinks` and default `SettingsPublicLinks()`. AI reporting, feed moderation/flagging, real owner/contact/domain and public policy/deletion URLs remain pending. Public release is blocked until appropriate controls/configuration are concrete. |
| QA-08 | Phone login removal and Chat Back have source wiring, not runtime evidence. | `LoginScreen` exposes Telegram/Apple/Google and `OnboardingRoot` has no phone step. Backend `PHONE_LOGIN_ENABLED=false` rejects phone sign-in/OTP. `CoachScreen` has `BackBar(onBack)` and `App` wires `onPop`; Telegram also has a Back control. Verify cancellation, keyboard, edge gesture and relaunch. Phone-attachment profile APIs remain separate capabilities. |

`LocalOnlyMode.enabled` was still `true` at the QA snapshot while online safety
controls were being finished. Therefore tests of the current local shell cannot
prove the approved authenticated candidate. Re-evaluate routing/data disclosures
once its explicit release capabilities are set.

## Common execution rules

Use disposable accounts A/B and synthetic content. Capture the candidate hash,
version/build, OS/device, language, entry path, expected/actual result, status,
timestamp and artifact link per scenario. Never place tokens, OTPs, real journal,
health or finance text in evidence. Keep production mutations outside this QA plan
until their scope is authorized and an isolated test account is available.

Run **every UI row** in English, Uzbek Latin, Uzbek Cyrillic and Russian, both
appearances, normal/large text, VoiceOver/TalkBack, reduced motion and relevant
Arabic/RTL content. Check translated errors/empty/loading states, button roles,
state announcements, focus order, keyboard dismissal, readable contrast,
44pt iOS/appropriate Android touch targets and safe areas. Run the narrow path
first, then full backend/shared checks and native flow verification required by
`AGENTS.md` after the build/host gate is cleared.

For every qualifying action, assert **one source write + one stable event ID**,
Today item/completion, relevant real-data balance inputs, one linked recurring
habit, XP once, streak from active local dates, level from total XP, exact-scope
learning/quiz eligibility, privacy/provenance. Repeat/double-tap/replay/restart
must not duplicate records, habits, plans or XP. Undo/delete must converge and
must not invent health/finance/social values.

**Status key:** `U` = untested functional/runtime scenario. Source observations
are recorded separately above. All UI rows currently have status `U`.

## UI and module smoke matrix

| ID / route coverage | Positive and persistence checks | Offline / error / cancellation checks | Status |
| --- | --- | --- | --- |
| UI-01 Language / welcome / first install / reinstall | Choose each locale, complete/skip welcome, relaunch, reinstall; expected language/intro/session behavior. | No network; unreadable preferences/Keychain; preserve pending deletion across permitted recovery paths; no unintended automatic login. | U |
| UI-02 Login Apple / Google / Telegram | Real disposable provider identity, token persistence, cached owner, profile hydration, sync armed only after ownership. | Provider unavailable/cancelled, browser abandoned/timeout, denied contact, expired/wrong/replayed Telegram code, rate limit, disconnect mid-OAuth; localized retry. | U |
| UI-03 Removed phone login / Back navigation | No phone button, number/OTP route or reachable login dead control. Chat and Telegram Back return to the correct prior screen. | Back while loading/keyboard/streaming; Android system Back, iOS edge swipe; root tab Back; cancelled pending account replacement. | U |
| UI-04 Account A/B isolation / session expiry | Reauth same A retains A offline work; confirmed switch B wipes A locally before activating B; memory/photo caches reset. | Token B + DB A; DB owner missing; token write fails; refresh 401; transient timeout; cancel replacement; wipe/cache invalidation failure; pending deletion forbids switch. | U |
| UI-05 Today / hub / five root tabs / More | All tiles open intended modules; complete activity updates Today/balance/habit/XP immediately; reorder/preferences survive relaunch. | Empty account/untracked dimensions, corrupted route, no internet; no fabricated scores or default sample identity; loading ends. | U |
| UI-06 Profile / avatar / account contact fields | Edit valid profile/interests/convention; select photo; pending revision uploads once; correct remote avatar on new device. | Cancel picker, denied permission, oversized/bad photo, unavailable S3, offline selection, new photo during upload, another-account provider image; erase includes all owned versions. | U |
| UI-07 Settings / language / sync / sign-out | Switch locale; explicit sync count/outcome; sign-out wipes local account data while preserving agreed device preferences. | Double sign-out, logout service down, token-store/local wipe failure, back during work; no premature success callback; queued private data not assigned to B. | U |
| UI-08 Privacy / terms / help / licenses | Real localized destinations reachable in app and browser; actual owner/contact; accurate online data inventory; source/model/audio notices visible. | Offline fallback, broken URL, no configuration; no dead button or consent promise contradicted by traffic; links usable from deletion recovery. | U |
| UI-09 Account deletion confirmation / recovery | Cancel before request; confirm once; stable key; server acknowledgement before local wipe; distinguish primary deletion/external cleanup; relaunch recovery. | Timeout before/after commit, lost receipt write, expired token, offline 8+ days, secure-store corruption, refresh/wipe failure, concurrent confirmations, other-account token/key; no normal UI/sync escapes. | U |
| UI-10 Chat / Chat Back / local AI settings | Send answer/action; source cited; preview and confirm actions; stop stream; saved encrypted chat; Back returns; opt-out/clear work. | No model/unsupported locale/low RAM, cancelled generation, malformed tool JSON, untrusted source injection, absent book scope; no cloud fallback or unsupported claim; late chunks not persisted after clear/sign-out. | U |
| UI-11 AI reporting / external sharing if approved | Report a chosen answer, preview minimal payload/destination, submit once, real receipt/review route. | Cancel/offline/rate limit/server failure; no silent entire-history, health/journal upload; explicit consent before third-party AI; retry without duplicate reports. | U |
| UI-12 Learn home / subject / lesson | Load real subjects/lessons, complete selected lesson, restore completion, update connected models; local learning evidence remains understandable. | Empty/not-found subject, unavailable backend, missing translation/body, completion retry/replay; lesson selected before navigation matches displayed lesson. | U |
| UI-13 Decks / deck / flashcards / review | Create/edit/delete/import cards; due/all/filter/direction reviews; exact supplied scope; restore deck and review scheduling. | Missing source/deck, unsupported/bad import, duplicates, concurrent edit, offline/relaunch, delete confirmation; invalid route/filter cannot crash. | U |
| UI-14 Quran library / `surah:1..114` reader / mushaf / search | All surahs/counts, Arabic integrity, edition/source labels, jump/search/bookmark/settings, reading goal and both spiritual/educational balance; progress persists. | Missing meaning in selected locale, uncached edition, bad surah/ayah, no results, offline bundled Arabic, Arabic large text/RTL, interruption during load. | U |
| UI-15 Quran recitation / downloads / background player | Each offered reciter; play/pause/seek/next/repeat/speed; download and offline replay; background controls/audio notification; phone interruption resumes predictably. | No audio/network, partial/corrupt file, low storage, download cancel, Bluetooth unplug, audio interruption, app kill, permission denial; no unrelated background work. | U |
| UI-16 Quran quizzes library / `quran:quiz:N` | Only started/studied exact surah scope creates eligible quiz; submit/grade/review; retries do not duplicate goal or XP. | No studied source, unavailable translation, invalid number, no eligible goals, wrong answer, interrupted session; no invented Quran wording. | U |
| UI-17 Islamic study `study:quran_meaning/hadith/arabic` + categories | Browse, source/translation visibility, mark study/review/quiz, progress and habit/plan projections. | Missing edition/category, exact-scope unavailable; all four locales; offline content and error retries; absence reported accurately. | U |
| UI-18 Hifz home / setup / review | Enroll exact ayahs; set plan; grade/review due cards; resume; one graduation award and persistent FSRS state. | Empty due queue, invalid reference, duplicate enrollment, interrupted grade/sync, malformed schedule, repeat grade; source/XP atomic under failures. | U |
| UI-19 Prayer tracker / timetable / completions | Device/manual location, method/madhab/date/timezone; mark scheduled prayer; correct Today/habit/spiritual balance; local-day streak. | Denied location, no fix, polar/timezone/DST boundary, offline calculation, repeated completion, future/invalid instant, unavailable backend; no fake timing/HealthKit. | U |
| UI-20 Dhikr / adhkar | Select source/times, increment/reset/complete; persist counts/marks and relevant projections; Arabic/source visible. | Rapid/double taps, reset confirmation, interrupted persistence, offline/replay, selected locale unavailable; counts never invented. | U |
| UI-21 Journal / reflect / Tafakkur | Create/edit/delete real reflection, mood/prompt/date; exact private text persists; linked event excludes raw text. | Blank/too long, discard/cancel, save failure, delete offline/replay, account switch; no public publishing without explicit preview. | U |
| UI-22 Gratitude / prompts / favorites / challenge / stats | Save/edit/delete/favorite; challenge join/day completion; stats/history/export reflect real rows; plan/habit/balance/XP once. | Empty history, missing prompt, failed save/export, same-client-ID replay, throwback no content, offline changes/tombstones; export preview uses synthetic QA data. | U |
| UI-23 Habits home / template / create/edit / detail / stats / calendar / awards | Create recurring intention once; complete/increment/skip/undo; reorder/pause/resume/archive/delete; analytics derive actual records. | Empty/no search results; bad target/schedule; undo after replay; midnight/DST, failed write, nested Back/edge; no duplicate linked habits. | U |
| UI-24 Productivity / tasks / focus | Task CRUD and completion; focus/start/pause/reset/break; exactly one completed session and productivity plan/balance/XP; timers survive permitted lifecycle changes. | Empty tasks, invalid task, interrupted timer, app background/kill/time change, offline completion, reset/cancel/double completion; no award for an uncompleted session. | U |
| UI-25 Sport | Record actual activity/duration/intensity; view history; physical balance/plan/habit/XP updated and persistent. | Empty/no tracked metrics, impossible values, cancellation, permission denied if requested, offline/replay; no invented steps/vitals. | U |
| UI-26 Sleep home / history / stats / goals / bedtime+morning routines | Manual night/nap; HealthKit opt-in import/provenance/overlap dedupe; goals/routine marks; real recovery/balance/plan. | Denied/unavailable HealthKit, no samples, duplicate externalId, partial batch, invalid overlap/time/DST, offline edits/delete; accurately disclose account sync. | U |
| UI-27 Private social connections / circles / check-ins | Manually add/edit/delete person, record contact once/day, membership intent, private notes; social plan/balance/habit/XP. | Empty state, duplicate person/check-in, invalid names, failed write, offline/tombstone; address book never silently imported; another account cannot see notes. | U |
| UI-28 Public Thoughts / compose / like if approved | Publish preview, terms acceptance, real feed/pagination, like/bookmark; approved report/user block/moderation workflows. | No feed/errors, excessive text, repeated publish, unlike race, blocked content/users, moderation response, deleted author's content, offline retry; no fake social feed. | U |
| UI-29 Finance / entries / budget / savings goal | Record expense/income in correct currency/minor units; edit/delete, budget and goal progress; financial balance/Today projections. | Empty/untracked, invalid amount/currency, month boundary, multi-currency aggregation, insufficient/negative values, offline/replay/delete; no invented totals or financial promises. | U |
| UI-30 Appearance / shared navigation/search/dialog components | Theme/nav/serif/large text settings persist; all tabs/details/back stacks, search clear/cancel/keyboard Search, confirmations and shared feedback usable. | Theme missing, text expansion/RTL, reduced motion, cancel destructive dialogs, rapid navigation, retained transient state after account switch. | U |

## API route-family smoke matrix

For every protected resource use A/B ownership tests, unauthenticated/expired/revoked
tokens, malformed/oversized bodies, unsupported enums, validation envelopes,
timeouts/rate limits and request-ID-safe logs. Replayed commands use the **same**
key; changed payload with the same key must not silently become another action.
Positive functional tests need real persisted assertions. Every row is `U` for
live candidate functional smoke; unit/integration logs remain separate evidence.
All abbreviated account/auth/product paths in the table are under `/v1`;
health probes, the Google callback and optional Telegram webhook are mounted
at their separately registered top-level paths.

| ID / methods and route families | Positive/replay/persistence checks | Negative/offline/privacy checks | Status |
| --- | --- | --- | --- |
| API-01 GET `/health`, `/healthz`, `/ready`, `/readyz` | Correct readiness with actual DB/migrations; no sensitive configuration. | DB unavailable vs process alive; timeout; unauthenticated envelope where appropriate. | U |
| API-02 POST `/v1/auth/session`, `/auth/google/start`, `/auth/google/poll`; Google callback | Apple/Google verified identity and real persisted session; OAuth state/PKCE single-use. | Wrong issuer/audience/signature/code/state, callback abort, expired/replayed polling, no provider; phone provider rejected while disabled. | U |
| API-03 GET `/auth/telegram/bot`; POST `/auth/telegram/verify`; optional `/telegram/webhook` | Real configured bot, verified own contact, single-use code; correct session. | Wrong webhook secret/contact, spoofed code, expired/replay/rate limit, missing bot; no SMS/OTP logged. | U |
| API-04 POST `/auth/otp/start`, `/auth/refresh`, `/auth/logout`; `/me/phone/start`, `/me/phone/verify` | Disabled phone login sends no SMS; refresh and logout persistent session revocation; phone attach only if retained/authorized. | Expired/revoked refresh, refresh race, logout replay, rate limits, invalid/other user's number; terminal rejection closes shell without cross-account data loss. | U |
| API-05 GET `/me`; PUT `/me/profile`, `/me/interests`, `/me/prayer-settings`, `/me/email`; POST `/me/onboarding/complete`, `/me/photo` | Valid owned fields and exact photo revision; new device hydration; content bounded and object lifecycle correct. | Owner B, invalid date/handle/email/convention, duplicate identifiers, corrupt/oversized JPEG/PNG, unavailable storage, delete/upload race; no foreign object removal. | U |
| API-06 DELETE `/me`; GET `/me/deletion`; POST `/me/deletion/cancel` | Atomic account cascades, all sessions revoked, like counts corrected, exact JWT proof+key receipt; cancellation/deletion serialize; external cleanup eventually complete. | Lost reply/replay, key conflict/wrong owner, token expiry/8-day recovery, cancellation races, FK rollback, worker/storage/provider failures, backup retention; original bearer cannot access ordinary routes. | U |
| API-07 GET `/prayer/times`, `/prayer/completions`; POST `/prayer/track`, `/prayer/complete` | Correct coordinates/convention/date/timezone, idempotent completion, atomic source/event/read models/XP. | Bad date/timezone/coordinate/reference, future or duplicate complete, failed projector; return validation, never partial success. | U |
| API-08 POST `/coach/message`; GET `/coach/history` | If exposed: owned conversation/SSE order, bounded context, persistence, explicit third-party-AI consent. | Anthropic unavailable, client cancellation, other conversation owner, bad cursor/body, late stream; no raw prompt/token logs or silent cloud use. | U |
| API-09 GET/POST `/thoughts`; POST `/thoughts/{id}/like` | Only approved UGC scope: publication idempotency, pagination, like/unlike correctness, removal and moderation. | Other-owner mutation, oversized/invalid text, repeated publish, race, blocked/reported content, author deletion; no orphaned like-count projections. | U |
| API-10 GET `/subjects`, `/subjects/{id}/lessons`, `/lessons/{id}`; POST `/lessons/{id}/complete` | Real content and completion; exact lesson/user/scope; local-date XP/projections atomic and once. | Missing lesson/subject, invalid cursor/scope, repeated complete, failed write/projector, unsupported language; accurate unavailable data. | U |
| API-11 GET/POST `/trackers/{kind}` | Every accepted kind writes source and required ActivityEvent/projections using real typed data. | Invalid kind/payload/date/user, bad idempotency key, concurrent replay, projector failure; schema rejects unknown properties rather than guessing. | U |
| API-12 `/gratitude/*`: prompts; entries CRUD/favorite; changes/stats/insights/random/throwback/export; challenges join/complete; settings GET/PUT | All endpoints owned, cursor/tombstone convergence, challenge completion once; source+event+projections atomic; safe export. | Empty/missing rows, A/B access, invalid prompt/mood/body/date, duplicate key, export privacy, offset/timezone, failed projector. | U |
| API-13 `/habits/*`: catalog/dashboard/statistics/calendar/achievements; create/reorder; detail PATCH/DELETE; archive/pause/resume; entries/notes/note-delete | Correct recurrence/order/detail; entries/undo and achievements agree with shared semantics; one linked habit and XP. | Foreign IDs, invalid schedules/goal values, duplicate entry/key, note ownership, invalid calendar date, concurrent edits and delete. | U |
| API-14 `/quran/hifz`, `/quran/hifz/grade`, `/quran/hifz/plan` | Real ayah reference/due state/plan; source review and one graduation award atomic. | Invalid ref/grade/FSRS values, same-grade replay, progress failure after source mutation, wrong local-date boundary, concurrent grade. | U |
| API-15 `/sleep/*`: sessions upsert/batch/list/get/delete; changes/stats; routine GET/POST; settings GET/PUT | External record dedupe, partial batch statuses, source/ActivityEvent projection consistency and shared cursor convergence. | Overlaps, invalid durations/source, foreign session, mixed bad batch, change cursor boundary, tombstones, unavailable health import/DB. | U |
| API-16 POST `/sync/batch`; GET `/sync/changes`, `/sync/stats` | A offline writes -> server -> B device; same IDs, source scopes, projections, XP once; all schema versions understood. | New edit while inflight, crash after commit, unknown entity/property, rejected event, >10 failures, blocked rows, stale pull, date/clock conflict, cancellation/account switch/deletion; no lost work or foreign-owner replay. | U |

## High-priority multi-step scenarios

1. **All required connected actions:** start a surah; save gratitude; record manual
   and imported sleep; expense; focus/sport/social/worship/learning completion.
   Inspect each source record, event and all applicable projections before/after
   replay, not just the final toast. Perform the same actions through direct REST
   and the mobile offline/sync path where both are exposed.
2. **Offline two-device convergence:** A makes all actions offline, restarts, edits
   and deletes selected rows; reconnect while B concurrently changes another row.
   Deliver batches/replies twice and out of order. Verify no lost actions/duplicate
   XP; rejected source material remains recoverable rather than silently dropped.
3. **Shared-device isolation:** seed A with synthetic journal/health/finance/chat;
   expire/revoke its credentials; sign into A, then B with cancel/confirm branches.
   Inject token-store, SQL and cache-reset failures. No A content or outbox appears
   in B's UI or uploads under B's authenticated bearer.
4. **Deletion uncertainty:** interrupt before request, during server commit, after
   commit before receipt storage, during local wipe and during external cleanup.
   Kill/relaunch, change clock, remain offline beyond seven days. Neither a blind
   wipe nor access to ordinary product endpoints is an acceptable recovery shortcut.
5. **Release operations:** Oracle staging/production migration version, worker
   running/shutdown, object-version permissions, Apple revocation credentials,
   backup/restore and deletion-retention handling, TLS and Caddy routing. Verify
   final artifact/backend compatibility and post-deployment health plus authenticated
   actions. Production operations require the project's controls and user scope.

## Completion record

Root should replace each `U` with pass/fail/blocked and attach exact evidence when
it exists. Record failures with reproducible steps and candidate identity. After
the final fix, repeat its narrow scenario and affected integration paths; do not
relabel old passes as proof of a changed candidate. This checklist currently
establishes **planned coverage and source findings**, not a verified release.
