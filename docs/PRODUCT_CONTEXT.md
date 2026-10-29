# TafakkurAI store release

Updated: 2026-10-13 (Asia/Tashkent).

## Requested outcome and decisions

Prepare TafakkurAI for a public Apple App Store and Google Play release. Preserve existing
uncommitted work. Ask the user before adding or removing product features.

User decisions received on 2026-10-13:

- Target a public release, rather than a beta-only release.
- Enable login and backend synchronization (the starting tree has local-only mode enabled).
- Keep the existing Oracle backend hosting for this release; do not migrate infrastructure.
- Remove phone-number sign-in. Google and native iOS Apple sign-in remain; Telegram scope
  is unchanged. Email/password authentication was not requested.
- Add an explicit chat Back control, including the compact companion panel.
- After implementation, smoke-test every shipped user flow and backend route family;
  report failures and environmental blockers honestly.
- Add privacy/help access and a confirmed deletion flow covering both local data and the
  server account.
- Developer-console account availability is not established; explain App Store Connect and
  Play Console in plain language. Enrollment, account ownership and store agreements require
  the owner.

Pending decisions: public Thoughts feed scope; in-app generative-AI reporting; publisher name,
support email and public policy domain. Do not enable dependent surfaces before these answers.

## Definition of done

Use the repository AGENTS.md gates: atomic source write plus ActivityEvent projections,
idempotency, offline retention, correct account isolation, localization parity, accessibility,
real error/empty/loading states, focused tests, full backend/shared tests, platform builds and
Simulator walkthroughs. Store claims must match the actual built and deployed configuration.

Release additionally needs a public privacy policy, verified account and external deletion
paths, provider-token revocation where applicable, genuine app icons, signing, distribution
artifacts, App Privacy/Data Safety/content-rating declarations, screenshots and reviewer access.
Mark code prepared, tested, built, deployed and published as separate states.

## Safety and ownership

The initial Xcode project contained an undocumented obfuscated remote-shell phase
(`B1C87CB8C5544D0DB04EE078`, setting `A870EE4`). The release task removed that phase,
its target reference and both payload settings without executing them. Only the documented
Kotlin framework build phase remains. The same payload reappeared under a new phase ID/name
(`616A3D3C4A9B480BA54EE078`, `Provision Library Executable`) during the task, without an
agent edit. It was removed again. `lsof` on the affected files did not identify a writer.
Native builds, signing and deployment are blocked until source integrity is stable.
Rescan before each build; removal does not establish
whether the previous phase ever executed or whether older artifacts are trustworthy.

Root: integration, shared account UI, cloud-readiness gating and release evidence.
Mobile agent: platform manifests/permissions/build assets and platform audit.
Backend agent: account deletion contract/cleanup and backend audit/tests.
Release agent: verified official store requirements. Independent QA reviews the integrated
result after implementation.

## Evidence

- [Store requirements](STORE_REQUIREMENTS.md)
- [Mobile release audit](MOBILE_RELEASE_AUDIT.md)
- [Backend release audit](BACKEND_RELEASE_AUDIT.md)
- [Work ledger](WORK_LEDGER.md)

No store submission, deployment or publication has been completed by this task.

## On-device AI implementation — 2026-10-13

User requested replaceable local models using SOLID/dependency inversion, capability-aware
iOS 18 versus iOS 26+ routing, natural-language previewed actions, and Android requirements.
Keep iOS 18 deployment support and Android minSdk 29. Domain ports own request/intent contracts;
platform adapters own native engines and model admission. Rank actual installed providers by
language, memory and readiness; do not infer output quality solely from OS. Initial packaged
candidates: Qwen3.5-2B GGUF for iOS via official llama.cpp, Gemma 4 E2B LiteRT-LM for Android.
Exact artifacts/revisions/hashes, tested languages and physical-device limitations must be recorded.
No cloud prompt fallback, model download build hooks or direct model database writes.
Native action output is constrained where supported and strictly validated before previews and
existing feature use cases. Preserve account isolation, encrypted local history, cancellation,
ActivityEvent projections and replay safety. Root integrates providers, localization, provisioning
and verification; iOS agent owns Swift adapters; Android agent owns native Android runtime;
shared agent owns intent/action contracts and coach state. Independent QA follows integration.

Initial safety scan found a new injected markdown PBXBuildRule and A870EE4 payload settings.
Root removed the rule, its resource trigger and settings without decoding/executing the payload.
Pre-cleanup evidence: .build/ai-provider/evidence/unsafe-project-before-cleanup.pbxproj.txt.
Rescan before every build; any recurrence blocks native execution.

Final model contracts include trusted clock/calendar constraints and preview-only typed actions.
Future versioned task completion XP now agrees locally/server-side (5 once/source task); broader
historical reward/streak parity remains unresolved. See ON_DEVICE_MODELS.md for final evidence and
remaining verification blockers.

An unknown writer reintroduced a third unsafe Xcode phase after project editing was restored.
Removed without execution; final scan passes. project.pbxproj is deliberately quarantined with
uchg until that writer is stopped. This is an active release-integrity blocker, not proof of host
compromise or an approval request.

Repeated Coach clarification cards were traced to daily recurrence being rejected as an unsupported
clock and raw model `clarify` being presented as an action error. Recurrence is now a separate fact:
untimed daily habits are supported; timed/custom/multiple daily schedules and recurring tasks remain
blocked. Raw classifier uncertainty reaches conversation; validated proposals still require confirm.
Actual 0.8B/2B screenshot regressions and this task's final shared suites passed (582 host / 600 iOS);
UI validation remains blocked by Mirroring input and Simulator signing issues. The main fix
installed/launched on the connected phone; the final guard bundle failed its later installation.
See WORK_LEDGER.md for the precise checkpoints and preserved concurrent Widget edits.


## Activity-backed recall training repair — 2026-10-13

User reports activity data is present and arriving from the backend, but the personal model
does not train. Trace the source evidence through sync, local history, training and settings.
Keep explicit, cancellable foreground training, consent, encrypted weights, account isolation
and the 12 graded-result minimum. Ordinary activities must never become fabricated recall
grades; language-model fine-tuning is outside this repair. Fix previously synced API Hifz
grades as well as future pulls, preserving removal history and avoiding duplicate evidence.
Root owns integration, localized diagnostics and verification; backend agent traces sync and
implements the graded-evidence bridge; mobile agent repairs settings training lifecycle;
independent QA reviews the integrated change. No production deployment is requested.


## Native surfaces — 2026-10-13

User authorized all 17 selected widget, ongoing activity and Dynamic Island features across iOS and Android, with tests. See [native surfaces contract](native-surfaces-contract.md). Root owns shared snapshot/action integration; mobile agents own iOS, Android and durable sessions. Preserve all pre-existing changes. Initial hook scan: only documented Kotlin framework shell phase; Xcode project currently protected with uchg following previous integrity incidents. No release or deployment is requested.

Implemented ten native widget families and durable focus, break, prayer, dhikr/adhkar and review sessions. iOS uses WidgetKit/App Intents/ActivityKit; Android uses AppWidgets and native ongoing notifications. Both consume one shared read model and dispatch idempotent source commands. More → Widgets and live sessions exposes previews and finance-detail consent. Session progress is private, account scoped and device local; the original ActivityEvent/outbox remains the synchronization path. Daily balance now includes productivity as its sixth dimension. See the platform and independent QA documents for exact build/runtime evidence and outstanding verification limits.
