# Product verification work ledger

## 2026-10-12 — Full application and endpoint check

### Outcome requested

Run the current TafakkurAI application and verify its backend endpoints and user-visible
functionality across the connected-system acceptance requirements in `AGENTS.md`.

### Status

- **Build and runtime verification: blocked.** The uncommitted Xcode project contains an
  undocumented `Build Target Libraries` shell phase that decodes a remote response and pipes it
  to `sh`. Repository policy permits only the documented Kotlin framework build phase.
- **No Gradle, Xcode, Simulator boot/install/launch, or Android runtime command was run after the
  blocker was found.** The injected project file reports a modification time of
  2026-10-12 09:45:26 +0500.
- **Live API boundary smoke check: partial pass.** Against the API origin currently present in the
  iOS project, `/health`, `/healthz`, `/ready`, and `/readyz` returned 200. All 76 protected route
  shapes returned the expected 401 missing-token envelope. Safe malformed requests to session,
  OTP start, refresh, Telegram verify, and Google poll returned 422 validation envelopes.
- **Authenticated endpoint behavior and user flows: untested.** No test credentials were used and
  no externally mutating auth or product request was made.

### Evidence and blockers

- Build hook: `iosApp/iosApp.xcodeproj/project.pbxproj` (`Build Target Libraries`, `A870EE4`).
- The extra phase is absent from committed `HEAD`; only the Kotlin framework phase is expected.
- The mobile source currently enables local-only mode, so its registered HTTP operations are
  rejected before transport in normal runtime configuration.
- The backend statically registers 88 unconditional routes plus an optional Telegram webhook.
- Focused Go checks completed before the all-build stop was tightened: backend server/auth tests,
  the full Go suite, and the race-enabled Go suite passed. These do not clear the runtime blocker.
- Source-only localization parity passed: English, Uzbek Latin, Uzbek Cyrillic, and Russian shared
  catalogs each contain the same 2,219 keys.

### Highest-priority findings

1. Remove and investigate the injected Xcode phase before any further build or release work. If a
   Release build ran after its timestamp, treat the host and developer credentials as potentially
   compromised.
2. Terminal authentication failure can retain one account's local private data and later attach or
   backfill it under another account.
3. Offline sync events are permanently deleted after ten failed attempts without a dead-letter or
   recovery path.
4. Direct gratitude, sleep, prayer, and Qur'an backend mutations do not atomically append/project
   the required `ActivityEvent`, so source state and Today/balance/habits/XP can diverge.
5. Local and server progression award semantics differ for non-study activities.
6. Starting a surah updates spiritual balance but not the required educational balance.
7. Shared clickable UI behavior lacks consistent roles, state semantics, and minimum touch targets;
   no Compose UI semantics suite exists.

### Next verification gate

After the unsafe phase is explicitly removed and the host is considered trustworthy, repeat the
hook scan, then run focused tests, the full backend/shared suites, Android compilation, and an iOS
Simulator walkthrough in all four locales. Authenticated endpoint checks need a disposable test
account and isolated test data.


## 2026-10-13 — replaceable offline language-model implementation

Scope authorized by the user: stronger on-device answers and semantic actions, iOS 18 compatibility,
iOS 26+ capability routing, replaceable providers through dependency inversion, Android requirements.
Existing unrelated changes were preserved; no release, commit, push, deployment or external message.

Implemented a domain `OnDeviceLanguageModel` port and a separate `LocalIntentInterpreter` port.
Shared code requests bounded TEXT or schema-constrained ACTION_JSON. Native adapters own llama.cpp,
Foundation Models and LiteRT-LM. Typed proposals are validated and previewed before the existing
feature commands/event path can write. Ready-model interpretation has no keyword intent gate;
the deterministic parser remains an unavailable-model fallback. Clock/date facts constrain arguments,
not intent. Public surah metadata grounds study recommendations even with personalization off.

Default iOS package: pinned Qwen3.5-2B Q4_K_M and 0.8B Q8_0 via official llama.cpp b11425;
optional 4B Q4_K_M is verified in a separate staging directory, not the default app bundle.
iOS target remains 18.0; system Foundation Models are used on eligible iOS 26+ hardware/locales.
Android minSdk remains 29; Gemma 4 E2B / LiteRT-LM 0.17.0 requires arm64, 8 GB total RAM and
2 GiB free. Its 2.59 GB weights are staged outside the base APK and require deliberate private
provisioning. No prompt cloud fallback, hidden weights downloader or executable download build hook.

Verification evidence is under `.build/ai-provider/` (ignored generated artifacts): backend Go tests
passed. Full shared run failed with Android 540 tests / 8 failures and iOS 561 / 11 failures plus
aggregated report errors; unresolved balance/habit/sleep/sync results are not declared green.
Earlier focused runs passed 84, then 66, then 83 tests. Final calendar/projection run passed 114
Android-host tests and 125 iOS Simulator AI/projection tests, with no failures or skips.
Native package/schema 13 and router 7 checks passed. KMP device/simulator frameworks and Android
APK built; unsigned native Simulator build compiled the real Swift adapters/KMP exports successfully.
Raw signed builds encountered recurring Finder metadata; an explicitly staged app installed/launched
in Simulator before the final schema/date edits. Device installation failed with CoreDevice 4016.
The toolchain-visible phone reported iOS 27; this does not verify the user's iOS 18 device.
Current GUI verification is blocked because CUA reports that the Mac is locked; unlock was requested.

Real model experiments used non-private prompts and the same native inference implementation on Mac.
The final production prompt classified the original surah recommendation as `none` and the Uzbek
keywordless reminder as create_task at exactly 22:00. Both 2B/4B used the verified source catalog in
short surah advice; model prose remains fallible. These are specific regression examples, not a
language-quality certification or iPhone performance benchmark.

Build safety: two injected executable Xcode rules/phases were removed without execution. Evidence
is retained at `.build/ai-provider/evidence/unsafe-project-before-cleanup.pbxproj.txt` and
`unsafe-project-reintroduced.pbxproj.txt`. An unknown writer reintroduced the payload once; the
project was temporarily made immutable during reviewed builds. `scripts/check_build_hooks.py`
checks the exact sole documented Kotlin phase and Gradle files before every build. Removing a hook
and passing that scan does not establish host trust. The temporary immutable flag was removed after final builds; a third unsafe phase
was then injected. It was removed without execution and the project was quarantined immutable again.
The final hook scan passes, but the unknown writer remains a release blocker.


Final integration results: both unsigned Xcode targets succeeded, and the final ad-hoc-signed
Simulator app installed/launched (PID 11654 before the focused native test run). Interactive UI
verification remains blocked by the locked Mac; physical installation remains blocked by CoreDevice
4016. Generated task/habit categories now use required canonical source IDs; the actual 2B worship
example returns faith instead of defaulting to personal. Four catalogs have identical 2,251 key sets. Full shared failures remain open.

A bounded backend correction now mirrors future versioned task completion rewards: 5 XP once per
source task, with no award for creation/edit/delete/undo. No API, schema migration or repository
transaction changes. Focused tests, disposable PostgreSQL concurrency/replay/isolation/rollback,
full Go, race and vet passed (116 top-level tests / 257 cases in each full/race run; zero skips/fails).
Independent review found no new defect. Historical daily XP is preserved; old-fact repair may add
5 alongside past 3 XP. Full streak parity, pre-envelope identity repair and other feature rewards
remain out of scope. Logs: backend-task-{all,race,vet}.log under the evidence directory.


Final checkpoint: latest category-constrained build installed/launched in Simulator via simctl
(PID 71426). AppStage verified before renaming; Finder metadata still reappears on .app paths,
so cleanup immediately preceded installation. No interactive UI verification is claimed.
After restoring project write access, a third injected Compile Code Assets phase appeared.
Removed without execution; evidence saved as unsafe-project-third-reintroduced.pbxproj.txt.
Final source scan passes. project.pbxproj remains deliberately immutable (uchg) until the unknown
writer is stopped; this restriction is intentional and must be reported to the user. No further
builds were run against the unsafe configuration. Final task status: code/build work implemented,
interactive hardware/GUI validation and broader shared failures unresolved; not release-ready.

## 2026-10-13 — repeated clarification-card regression

The user's screenshot exposed two separate causes. Clock parsing treated daily recurrence as an
unsupported time, and the interpreter prompt rejected all recurrence, so a correct daily habit
proposal was refused. Separately, a small model's raw `intent:clarify` was displayed as the generic
action-error card even for a personal-history question. READY describes provider availability,
not classification accuracy.

Recurrence now has its own domain fact. Untimed daily habits use the existing DAILY/ANYTIME command;
recurring tasks, timed/weekly/custom habits and multiple daily occurrences are refused. The interpreter
prompt states this capability and separates personal-history questions from mutations. Raw model
clarification returns to the chat responder; invalid decoded action arguments still block preview.
No model prose can execute, and action confirmation still consumes exactly one validated proposal.
Independent read-only review verified that boundary and found a count-before-daily gap; the final
guard and an eight-case multilingual regression close it without claiming arbitrary NLP completeness.

Actual 0.8B/2B native runtime before/after checks used the production prompt and request schema.
After the fix both classify the screenshot's personal-surah question as `none`, family call as
`create_task`/social at 19:00, and daily reading as `create_habit`/reading. The 0.8B retains request
wording in its habit title; these bounded examples do not certify general quality or phone latency.

The earlier full-shared failures were superseded by a passing unfiltered run: host 572 and iOS 593
tests, zero failures/errors/skips, independently counted from XML reports. A later recurrence guard
and focused rerun passed 139 host tests. Final rebuild/full-suite results are recorded below.
Unrelated concurrent source edits were preserved; this fix is not credited for unrelated suites.
All backend tests passed after the main clarification fix. Native/KMP device/Simulator and Android
builds passed; the first Gradle daemon exit was followed by a successful bounded retry.

The clarification-fix app installed/launched on the connected iPhone 14 Pro without uninstalling or
resetting its data. User locked the phone and Mirroring showed the Today screen. Mirroring coordinate
input fails with CUA `-10005 noWindowsAvailable` although screenshot/menu/keyboard controls work;
phone Coach behavior is not declared verified. The existing Simulator had account-deletion recovery
state and was preserved; an isolated fresh Simulator was created. Its first app signing used empty
entitlements, leading to Keychain -34018 and a white startup screen. Signature repairs retained the
existing app's identity/Keychain group and encryption remained fail-closed. They installed but failed
to spawn (POSIX 3); no Coach flow was reached.
Evidence is under `.build/ai-provider/clarification-repro/`. The Xcode project remains intentionally
immutable; the last hook scan passes and the previously reported unknown-writer release blocker remains.

Final checkpoint for this regression: focused host tests passed 139 cases. The final unfiltered shared
run passed 582 host and 600 iOS tests, zero failures/errors/skips, and rebuilt both KMP frameworks and
the Android APK successfully. Both unsigned Xcode builds succeeded before a concurrent Widget target
addition. The locale check found identical 2,253 key sets. This fix added no localization strings.
A standard signed Simulator build generated simulated entitlements, but the new Widget target first
failed its required zero-argument initializer. Concurrent edits supplied the initializer; root
preserved them. Subsequent guarded builds reached Widget CodeSign and failed due recurring Finder
metadata, even after manual artifact cleanup. No Widget/project edits were made by this fix.
The final phone bundle was signed/verified with the existing certificate/profile; installation failed
with interrupted remote installer (IXRemoteErrorDomain 6), then CoreDevice 4016. Main clarification
fix installation/startup succeeded earlier; the subsequent multiple-occurrence guard is not claimed
installed. Interactive regression remains unverified. Root did not bypass encryption, delete existing
account data, or relax action confirmation. Logs retain both successes and failures.


## 2026-10-13 — activity-backed recall training repair

Implemented: API Hifz grades previously arrived as immutable activities while the recall reader
used only feature review tables. A read-only validated bridge now includes existing and future
stored API grades, preserves native grade/schedule authority, deduplicates semantic deliveries,
filters owners/future instants and respects later removal/clear facts. No source rows, XP or
outbox work are created. Settings refresh no longer loses an active training result/loading
completion; opt-in immediately loads counts. All four catalogs show available/required results
and distinguish a storage error from empty history.

Verified: focused Android 38 and iOS 49 tests; full Android-host 582 and iOS Simulator 607 tests;
zero failures/errors/skips. Backend `go test ./...` passed. Every build-hook scan passed.
Independent QA reviewed lifecycle/privacy paths, event contract, native dedupe and the 5000-row
removal tie boundary. Evidence: [training repair verification](training-repair-verification.md);
logs and XML: `.build/training-repair/`.

Not installed/deployed: CUA cannot bind the Simulator app, so interactive UI/VoiceOver and
physical-phone verification are unverified. The new build was not installed on the user's phone.
This repairs graded recall training; ordinary activity does not train an LLM. Existing local-only
transport policy and native remove/re-enroll history behavior remain outside this change.


## Native surfaces — 2026-10-13

User authorized all 17 selected widget, ongoing activity and Dynamic Island features across iOS and Android, with tests. See [native surfaces contract](native-surfaces-contract.md). Root owns shared snapshot/action integration; mobile agents own iOS, Android and durable sessions. Preserve all pre-existing changes. Initial hook scan: only documented Kotlin framework shell phase; Xcode project currently protected with uchg following previous integrity incidents. No release or deployment is requested.
