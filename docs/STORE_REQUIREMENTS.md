# Store release requirements

Checked against official Apple and Google sources on **2026-10-13 (Asia/Tashkent)**.
This is a source and policy audit, not evidence of a successful build, store upload,
review, deployment, or runtime verification. Console/account state was not inspected.
The platform audit owns build configuration and signing fixes. The user has now
selected **public release with login and backend sync enabled**, and approved
privacy/help and account deletion. AI reporting and public-community moderation
decisions were still pending when this document was updated. Approval of scope is
not evidence that implementation or deployment is complete.

## Submission baseline

| Platform | Requirement in force on the audit date | Evidence and qualification |
| --- | --- | --- |
| App Store | Build uploads with **Xcode 26 or later and iOS 26 SDK or later**. | Apple's [announcement dated 2026-02-03](https://developer.apple.com/news/?id=ueeok6yw) gives **2026-04-28** as the effective date; [upcoming requirements](https://developer.apple.com/news/upcoming-requirements/) confirms it. This is the build SDK, not the minimum supported device OS. |
| App Store future gate | Apple's current submission page lists iOS 27 SDK and iOS 15 minimum deployment target for **April 2027**. | [Submitting](https://developer.apple.com/app-store/submitting/). Do not misreport this future gate as today's minimum. |
| Google Play | New phone apps and updates must target **Android 16 / API 36 or higher**, effective **2026-08-31**. | [Target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en). A requested extension can run to 2026-11-01; eligibility/grant is unknown and must not be assumed. |
| Google Play native libraries | API 35+ apps must support **16 KB memory pages on 64-bit devices**. | The current [Android compatibility guide](https://developer.android.com/guide/practices/page-sizes) states an update release cutoff of **2027-02-01**. The older [2025-05 announcement](https://android-developers.googleblog.com/2025/05/prepare-play-apps-for-devices-with-16kb-page-size.html) stated 2025-11-01. Use the current guide and actual Console warnings for this release; native compatibility still needs artifact inspection and runtime verification. |

Google's Help pages do not expose a reliable publication date in the retrieved content;
the table records their explicit effective dates, not invented publication dates.

## Baseline source and approved release scope

The paths below describe the source at audit start. The approved candidate must
enable login and backend sync; therefore account deletion, online privacy,
provider setup, authenticated QA and reviewer access are now active gates.
Turning off `LocalOnlyMode` also exposes public Thoughts under current routing,
so the feed needs a separate approved moderation scope or an explicit release flag.

- `shared/src/commonMain/kotlin/com/example/tafakkurai/LocalOnlyMode.kt:5` sets
  `enabled = true`. `uz/tafakkur/di/SharedModule.kt:202` disables user-data backend
  transport; `:455` disables activity sync enqueueing. Public recitation remains separate.
- `OnboardingRoot.kt:52` bypasses account login in local mode. `App.kt:624` routes the
  Thoughts tab to the private `SocialScreen`, rather than the public feed.
- `screens/Settings.kt:128` offers local erase/sign-out through `PrivateAccountGateway`.
  `settings/domain/SettingsDomain.kt:31` exposes `signOut()`, not remote account deletion.
- `screens/Coach.kt:90` renders AI responses. `docs/ON_DEVICE_MODELS.md` documents
  Android LiteRT-LM and iOS Foundation Models, with honest unavailable/language fallbacks.
  No in-app AI report/flag action was located in this screen or its view model.
- HealthKit sleep import is declared in `iosApp/iosApp/iosApp.entitlements:31` and
  implemented by `shared/src/iosMain/kotlin/com/example/tafakkurai/sleep/health/HealthKitSleepBridge.kt`.
  Location, health and photo purpose strings exist in all four iOS locale folders.
- No public privacy/support URL, complete privacy-policy screen, account-deletion web
  page, or store metadata package was located in the audited source. A footer saying
  that data is private is not a complete privacy policy.

## Requirement matrix

**Missing** means evidence was not located in this audit. **Conditional** means the
requirement depends on an enabled capability. **Unknown** means Console, credentials,
release artifacts, or runtime evidence is needed. None of these states implies approval.

| Gate | Actual requirement and official source | TafakkurAI evidence / next evidence needed |
| --- | --- | --- |
| Privacy policy and support — **Missing** | Both stores require accessible privacy information; Play requires a public, non-geofenced, non-PDF privacy URL and in-app policy access. Include identity/contact, handling, sharing, security, retention and deletion. Apple also requires reachable support. [Play User Data](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en); [Apple 1.5 / 5.1.1](https://developer.apple.com/app-store/review/guidelines/). | Settings contains a short `PrivacyFooter`, with no policy/contact destination found. Need a real developer identity, privacy contact, public URL and localized in-app entry point. |
| App Privacy / Data Safety — **Unknown** | Complete accurate disclosures, including dependencies and vendors. Apple's collection definition concerns data transmitted off-device and retained beyond servicing a request; local storage is not automatically collection. [Apple App Privacy](https://developer.apple.com/app-store/app-privacy-details/); [Play Data Safety](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en). | Verify the final binary's actual traffic and vendor retention. Local-only user records and disabled sync do not establish “no data collected”: streamed audio/public services can receive IP/request data. No label submission evidence exists. |
| Apple privacy manifests — **Missing / artifact verification pending** | Covered APIs require approved reasons; listed third-party SDKs require manifests and, for binary dependencies, signatures. [Manifest documentation](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files); [SDK requirements](https://developer.apple.com/support/third-party-SDK-requirements/). | No `.xcprivacy` file was located in the repository at audit start. Platform audit must inspect app and bundled SDK manifests, required-reason API usage and Xcode archive validation. A blanket “no collection” manifest is insufficient evidence. |
| Account deletion — **Active / implementation and verification pending** | Account creation requires an easy in-app deletion path; Play also requires an external deletion resource. Delete associated data, disclose legitimate retention, and handle Apple token revocation. Logout/deactivation does not qualify. [Apple deletion guidance](https://developer.apple.com/support/offering-account-deletion-in-your-app/); [Play deletion guidance](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en). | User approved this feature. Backend work owns `DELETE /v1/me`; require server/data/object deletion, local wipe, sessions/provider handling, a real external web resource, and replay/ownership tests. Baseline sign-out is insufficient. |
| Social login — **Active / verification pending** | If a third-party service authenticates the primary account, offer an equivalent privacy-preserving login unless an exception applies. [Apple 4.8](https://developer.apple.com/app-store/review/guidelines/). | Google/Telegram/Apple implementation exists in `onboarding/OnboardingWiring.kt`. Verify Sign in with Apple capability, provisioning, configured providers and equivalent review access in the authenticated candidate. |
| Generative AI — **Missing report path** | Apps generating AI content must prevent restricted content and provide in-app reporting/flagging to the developer. The policy does not exempt on-device models. [Play AI Generated Content](https://support.google.com/googleplay/android-developer/answer/13985936?hl=en). | Generative adapters exist; `Coach.kt` has no located report path. Need user-approved reporting with minimal, previewable data sharing and a real receipt/review process. Retrieval-only responses should remain accurately identified. |
| Third-party AI sharing — **Conditional** | Disclose personal data sharing with third-party AI and obtain explicit permission before sharing. [Apple 5.1.2(i)](https://developer.apple.com/app-store/review/guidelines/). | The native inference adapters are documented as local and without HTTP. Do not turn on cloud chat silently; any future cloud/report submission needs destination, purpose, retention and consent coverage. |
| Public user-generated content — **Active if current online routing is enabled / decision pending** | Public UGC requires reporting, blocking and moderation, with rules accepted by users. [Play UGC](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en); [Apple 1.2](https://developer.apple.com/app-store/review/guidelines/). | Disabling local-only mode exposes public `ThoughtsScreen` under `App.kt:624`. Report/block/moderation evidence was not located. Approve and implement moderation, or separately authorize a release flag for the feed; do not silently remove it or treat private contacts as public UGC. |
| Health and permissions — **Declaration unknown** | All Play apps complete the Health apps declaration, including apps without health features. Declare actual sleep/fitness functions. Health-related functionality needs privacy coverage; medical claims trigger extra requirements. [Declaration form](https://support.google.com/googleplay/android-developer/answer/14738291?hl=en); [Health policy](https://support.google.com/googleplay/android-developer/answer/16679511?hl=en). | Sleep tracking and HealthKit read-only import are real capabilities. Android currently requests location, not Health Connect. Test denial/unavailable states, avoid invented sensor data and unsupported medical claims; do not declare no health features. |
| Background audio — **Console declaration unknown** | API 34+ foreground service types need manifest and Play Console declarations with supporting use-case evidence. [Foreground service requirements](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en). | Android declares `FOREGROUND_SERVICE_MEDIA_PLAYBACK` and `QuranPlaybackService`; iOS declares background audio. Verify user-started playback, visible controls/notification, interruption, stopping and background behavior; prepare the requested demo evidence. |
| Age rating / audience — **Unknown** | Complete Apple age-rating questions, Play content-rating questionnaire and target-audience declarations accurately. Apple's updated questions became required by 2026-01-31. [Apple rating](https://developer.apple.com/help/app-store-connect/manage-app-information/set-an-app-age-rating/); [Play rating](https://support.google.com/googleplay/android-developer/answer/9859655?hl=en); [Play audience](https://support.google.com/googleplay/android-developer/answer/9867159?hl=en). | No approved rating/audience evidence. Religious learning does not determine a rating by itself. Account for actual AI output/content and enabled communication; do not choose a rating merely to avoid child policies. |
| Reviewer access / completeness — **Active / access unknown** | Give reviewers unrestricted access and instructions; for login, provide usable review access. Ship complete behavior and accurate screenshots/metadata. [Apple 2.1 / 2.3](https://developer.apple.com/app-store/review/guidelines/); [Play review access](https://support.google.com/googleplay/android-developer/answer/15748846?hl=en). | Public authenticated release needs a disposable, functioning review account/path. OTP/Google/Telegram flows must be reviewable without owner-dependent approvals. Explain model requirements/fallbacks, permissions, audio and deletion in review notes. Runtime and listing evidence are pending. |
| Distribution / signing — **Unknown** | New Play apps use signed AABs with Play App Signing; iOS distribution uses an Apple Developer Program team and valid distribution provisioning. [Android signing](https://developer.android.com/studio/publish/app-signing); [Apple distribution](https://help.apple.com/xcode/mac/current/en.lproj/dev91fe7130a.html). | Require bundle/app ID match, unique version/build numbers, upload-key custody, capability-matched provisioning and validated release artifacts. Source configuration is not proof of signing or upload. |
| New Play personal-account testing — **Conditional / unknown** | Personal accounts created after 2023-11-13 need a closed test with at least **12 testers continuously opted in for 14 days**, then a production-access application. [Official testing requirement](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en). | Account type/date and production access are unknown. This gate is not automatically applicable to organization/older accounts; satisfying test duration is not itself production approval. |
| Encryption / content rights — **Unknown** | Determine Apple export compliance for encryption. Possess appropriate content/service redistribution and media permissions. [Apple export compliance](https://developer.apple.com/help/app-store-connect/manage-app-information/overview-of-export-compliance/); [Apple 5.2](https://developer.apple.com/app-store/review/guidelines/). | `docs/ON_DEVICE_MODELS.md` documents AES-GCM and platform crypto. `docs/quran/README.md` records Tanzil source, checksum and terms; full translations/model weights are not bundled. Obtain evidence for the exact model and recitation/audio caching rights; do not assert exemptions/licenses without review. |

## Data handling inventory for the online candidate

This table is source evidence, not a completed store label. Purposes are app
functionality/account management unless actual operations show others. Vendor
contracts, server logs, backups, retention and deployment configuration remain
unknown. Do not guess a hosting provider, owner, support address, or data-retention
period. Service-provider exceptions to Play's “sharing” definition require the
actual relationship to qualify; transmission/collection must still be assessed.
[Play disclosure definitions](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en).

| Data / feature | Source-backed recipient and behavior | Candidate disclosure / evidence still needed |
| --- | --- | --- |
| Account identity, display name, email, phone, provider ID and profile fields | TafakkurAI API/PostgreSQL; `backend/internal/auth/providers.go:101` reads provider subject/name/email/picture; auth/session and profile repositories persist account state. | Account identifiers/contact information collected and linked to account; determine actual optional vs required fields. |
| Journal/gratitude text, mood, finance entries/budgets/goals, manually entered social names/relationship notes, habits/tasks/learning/worship history | TafakkurAI API/PostgreSQL. `sync/SyncSchema.kt:40` syncs non-excluded primary-key tables by default; `SyncPayload.kt:72` materializes **all columns**. `TafakkurJournalEntry.sq`, `Finance.sq`, `Social.sq`, `Habit*.sq` and learning tables are not excluded. | User content, financial information, sensitive/religious information, manually entered contact data and activity data; disclose private account sync. ActivityEvent text minimization does not prevent full source-row sync. |
| Sleep records, HealthKit-imported sessions, stages/vitals/mood/notes | TafakkurAI API/PostgreSQL through generic sync. `SleepSession.sq:17` includes `source`, `externalId`, `segments`, `vitals`, `moodOnWaking` and `note`; it is not excluded by `SyncSchema`. | Health data collection is active when sync is enabled, including imported records. Verify permissions/disclosure and health-provider terms; do not claim sleep stays exclusively on-device. |
| Profile photo | TafakkurAI `/v1/me/photo`, then configured S3-compatible object storage. `OfflineFirstProfilePhotoRepository.kt:60` uploads selected bytes. `backend/internal/config/config.go:74` configures S3/MinIO-compatible storage but does not identify the actual operator. | Photos plus account linkage; disclose actual storage vendor/location/retention after operations evidence. Generic-sync exclusion of `profilePhoto` does not mean no photo upload. |
| Local AI messages, AI preferences/personal model and imported source text | Device only in current mobile wiring. `SharedModule.kt:305` binds `LocalGroundedResponder`; `SyncSchema.kt:47` excludes `localAiMessage`, `localAiPreference`, `localAiModel`, `vocabularySource`. Derived flashcards/learning records can sync. | Do not label local chats as cloud-collected merely because auth sync is enabled. Reporting may add an opt-in upload later; update labels then. |
| Cloud coach text/history — backend capability, no current mobile call established | **Anthropic**, `https://api.anthropic.com/v1/messages`; `backend/internal/coach/service.go:48` persists prompts/replies and sends up to 20 context messages. Mobile `CoachViewModel` currently uses the local responder, not `CoachApi`. | If this capability is exposed, disclose server storage and Anthropic transfer, obtain explicit third-party-AI consent, and determine vendor retention. Enabling login alone does not prove cloud chat use. |
| Google / Apple identity | Google OAuth `accounts.google.com` / `oauth2.googleapis.com`; Apple system authorization and Apple public signing keys. `auth/google.go:28`, `auth/providers.go:22`, `onboarding/OnboardingWiring.kt`. | Explain chosen-provider authentication; verify OAuth credentials and Apple token handling. Public-key retrieval alone does not upload user tokens to the key endpoint. |
| Phone / Telegram identity | **Twilio** sends configured SMS OTP (`auth/otp.go:121`); **Telegram** bot obtains a user-shared contact and identity (`auth/telegram.go:24`, `internal/telegram/client.go:79`). | Declare phone/identity handling for enabled providers; verify which providers are production-configured and their real retention/contracts. |
| Quran/audio requests and network metadata | **everyayah.com** recitation CDN (`quran/QuranModels.kt:239`). `SharedModule.kt:426` currently binds `BundledQuranRepository`; `api.alquran.cloud` and `api.quran.com` implementations exist but are not the current reader binding. Bundled Tanzil Arabic needs no network. | Verify final runtime requests/retention and licenses. Audio requests expose IP and requested content to receiving infrastructure; whether retained/category declarations apply needs provider evidence. |
| Location / app preferences / operational metadata | Prayer calculations use device coordinates; `appPref` and `prayerCompletion.locationLabel` are syncable under the generic schema. API origin, request logs, device/platform metadata and backup operators require actual deployment inspection. | Trace exact preference keys before selecting precise/coarse-location categories. Do not assume no location leaves the device or invent analytics/advertising SDKs. |

## Approved work and pending decisions

1. **Approved: add privacy/support/license access:** localized Settings links/text, the genuine
   developer/contact details and a hosted public policy. This is needed for the current
   release; the hosting destination and identity must be supplied or chosen by the owner.
2. **Pending: keep generative AI and add reporting**, with a preview of precisely what is sent,
   or **ship retrieval/action assistance only** until reporting and model evaluation are
   ready. Either feature change needs explicit user approval.
3. **Approved: login, backend sync, public release and account deletion.** Implement and
   verify them before submission. **Pending: public community moderation or a feed release
   flag**; online routing currently couples feed exposure to the local-only switch.

No product feature was added or removed by this audit.

## Release verification gates

These are project/quality gates unless explicitly identified above as store policy:

- Resolve the unsafe-build-hook finding recorded in `docs/WORK_LEDGER.md`; re-scan
  before every build. This document does not clear that existing finding.
- Identify the exact candidate commit, version/build IDs, model/content artifacts and
  checksums. Validate a signed Android AAB and iOS archive with supported SDKs.
- Run focused and full backend/shared tests required by `AGENTS.md`; exercise affected
  iOS Simulator flows in all four locales. Attach actual results and environment blockers.
- Use physical-device evidence for HealthKit behavior, native key lifecycle, and advertised
  generative inference availability/performance. Simulator fallback is insufficient for
  those claims. Verify Android 16 and 16 KB compatibility of shipped native libraries.
- Check offline/restart, permission refusal, data erase, error/empty/loading states,
  localization, accessibility and each connected activity's projections/XP idempotency.
- Inspect actual traffic and vendor practices, then reconcile policy, consent UI, App
  Privacy, Data Safety, health/foreground-service declarations and screenshots.
- Record Console account, signing, review-access and testing gates separately. Built,
  tested, uploaded, review-approved, published and post-release verified are distinct states.

**Release decision:** no store-readiness approval is established by this audit.
