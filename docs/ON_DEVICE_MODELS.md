# Native on-device model setup

The application has native inference adapters for Android and iOS. These adapters do not own an HTTP client,
call the backend, upload prompts, or expose database write tools. A model receives only the
bounded context selected by the local AI repository. Local data retrieval and learning predictions
remain available when a generative model is missing or the requested language is unsupported.
The UI must describe that fallback accurately; it is not a generated LLM answer.

## Android

`AndroidOnDeviceLanguageModel` uses the pinned Google LiteRT-LM **0.17.0** Android runtime with
GPU initialization first, then CPU initialization if the GPU fails before generation. The current
Gemma 4 E2B IT descriptor requires **Android 10/API 29+, `arm64-v8a`, 8 GB total RAM
(8,000,000,000 bytes), no low-memory signal, and 2 GiB currently available RAM**. The generic
package loader permits a 4 GiB floor, but that does not reduce this model's 8 GB admission rule.
Admission checks do not establish sufficient RAM, response quality or speed on a particular device.

The exact 2,588,147,712-byte model is pinned in
`androidApp/src/main/assets/on-device-ai/descriptor.json` and documented in the adjacent
`PROVENANCE.md`. Its SHA-256 is
`181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`.
The descriptor and provenance are in base assets; **the model weights are outside the base APK/AAB**.
The explicit preparation command stages them under `.build/ai-provider/android-model/`:

```sh
python3 scripts/provision_on_device_models.py android-model
```

This command downloads one revision-pinned artifact and verifies its size and SHA-256. It is never
invoked by Gradle, Xcode or the application and does not execute downloaded code. Staging is not
installation: provision `model.litertlm` and the descriptor together into the app-private
`noBackupFilesDir/on-device-ai/` directory before inference. Until then the adapter reports
`MODEL_MISSING`. A production asset-delivery or explicit local-import flow remains release work.

For a replacement package, use a reviewed runtime-compatible instruct model up to 4 GiB and
metadata with the following schema:

```json
{
  "formatVersion": 1,
  "modelId": "the-reviewed-model-and-revision",
  "sha256": "replace-with-the-exact-64-character-lowercase-file-sha256",
  "languages": ["en"],
  "license": "the-model-license-and-required-notice-reference",
  "minimumDeviceMemoryBytes": 8000000000
}
```

The example is documentation, not a usable descriptor. Compute SHA-256 from the actual model file
with `shasum -a 256 model.litertlm`. The current descriptor's `uz`, `en` and `ru` entries are routing
policy based on advertised multilingual coverage, not evidence of evaluated language quality.
Evaluate Uzbek Latin/Cyrillic and Russian before making a release quality claim; tokenization
alone proves neither understanding nor action accuracy. Model license acceptance, conversion provenance,
redistribution rights, required notices and religious-content evaluation belong to the packaged
model release review. LiteRT-LM's runtime license does not grant rights to model weights.

If both reviewed files are supplied as bundled assets, runtime copies them in 64 KiB chunks to the app's private, backup-excluded
`noBackupFilesDir/on-device-ai` directory. Incomplete copies are not loaded. The adapter verifies
the file's SHA-256 before native initialization. It accepts only this app-private path; it has no
remote model URL and does not download a model. Development provisioning into that same private
directory is also supported, with both files present and the same validation.

Inference runs away from the UI thread, with four CPU threads on CPU fallback, a 4096-token
context ceiling and bounded output. Requests are serialized; a fresh conversation prevents stale private context
from leaking between turns. Cancellation calls the native `cancelProcess`, and conversation,
engine, weights and KV state are released at the end of each turn. This favors memory availability
over warm-start latency. A native initialization, context or memory failure yields an explicit
unavailable/error result; it never triggers cloud fallback.

## iOS

The app retains **iOS 18.0+**. `AppleLanguageModelRouter` selects the highest-ranked ready provider
for the request's locale, available files, current memory and thermal state. These are deployment
ranks, not measured quality rankings:

| Provider | Rank | Current admission/deployment |
| --- | ---: | --- |
| Optional Qwen3.5-4B Q4_K_M / llama.cpp | 400 | 8 GiB total RAM, 3.5 GB process headroom; staged separately, absent from the default app bundle |
| Apple Foundation Models | 300 | iOS 26+, eligible hardware, enabled/ready system model, supported locale |
| Qwen3.5-2B Q4_K_M / llama.cpp | 200 | Default custom model; 6 GiB total RAM, 2.3 GB process headroom |
| Optional Apple Core AI package | 140 | iOS 27+, actual SDK/package, validated model and embedded tokenizer |
| Qwen3.5-0.8B Q8_0 / llama.cpp | 80 | Default local fallback; 4 GiB total RAM, 1.5 GiB process headroom |

The two default GGUFs are folder resources under `iosApp/iosApp/TafakkurGGUFModels`. The manifest
also describes the optional 4B artifact; an absent file does not admit that candidate. Explicit
`ios-model` and `ios-light-model` provisioning commands write the default assets; `ios-quality-model`
stages the 4B package under `.build/ai-provider/quality-model/`. Provisioning a 4B file for a build
is a deliberate package change, followed by integrity and device evaluation, not a build hook.
For a 4B quality build, replace the 2B resource with the 4B resource and retain the 0.8B fallback;
avoid accumulating all model weights in one app bundle. The default package remains 2B + 0.8B.
See [reviewed native dependencies](../iosApp/Frameworks/README.md) for sizes, hashes and failover,
and [Core AI–KMP setup](CORE_AI_KMP.md) for the optional Core AI integration.

`AppleOnDeviceLanguageModel` uses `SystemLanguageModel.default` from Apple's FoundationModels,
installed by the native Swift app before the shared UI starts. It requires **iOS 26 or later**, an
Apple Intelligence eligible device, Apple Intelligence enabled, and a system model that is ready.
On iOS 18, eligible installed custom GGUFs provide generation; local retrieval and predictions
remain available if none is ready. The system owns the Apple model
installation; the app neither bundles Apple weights nor uploads user data for inference.

The adapter checks `availability` and `supportsLocale` on every request. An unsupported locale,
including Uzbek, which Apple's current supported-language list does not include, yields `LANGUAGE_UNSUPPORTED`.
It does not silently switch languages. Simulator runs can verify availability/error handling and
local fallback, but cannot establish physical-device inference performance or model availability.

Streams contain cumulative snapshots. Cancelling the Kotlin flow cancels the Swift Task and
prevents late snapshots from being persisted. Each turn uses a new `LanguageModelSession` and
a bounded response-token budget. Errors are reduced to typed reasons, without logging native
exception descriptions that may contain prompt excerpts. No Private Cloud Compute model is used.

## Shared action contract and replaceable providers

Presentation and shared AI orchestration depend on the domain `OnDeviceLanguageModel` port,
not Swift, LiteRT, HTTP or SQL. Native composition roots inject implementations. Model file
validation, hardware admission, engine execution, intent interpretation and action execution have
separate owners. Adding a provider does not require changing the domain or chat screen; the small
availability/generation/cancellation contract keeps platform capabilities outside domain code.
These boundaries implement dependency inversion, single responsibility and substitutable providers.
They do not certify that every repository module already follows SOLID.

Intent generation uses a trusted **per-request `ACTION_JSON` schema** from
`OnDeviceActionSchema.forFacts`. llama.cpp converts it to GBNF, Foundation Models to a dynamic
generation schema, and LiteRT-LM uses JSON response constraints. Constraints select the response
shape and require canonical task/habit category IDs so an omitted worship category cannot
silently become a productivity task; `ActionJsonDecoder`, shared domain validation and action preview still decide whether an
action can run. A model never receives a database write tool or executes its own output.

`LocalTemporalFacts` supplies a bounded `VerifiedClock` from explicit user text. Exact clocks
constrain the action time; missing clocks forbid invented times; ambiguous or unsupported relative
or prayer-relative times request clarification. The semantic model still classifies intent.
`LocalCalendarFacts` similarly constrains the task/activity date and rejects invented dates.
Unsupported weekday/relative-date expressions require clarification. `LocalRecurrenceFacts` supplies
`VerifiedRecurrence` separately from the clock. A daily habit without a clock uses the existing
DAILY/ANYTIME habit command; recurring tasks, weekly/custom habits and timed habits remain unsupported.
Historical/future activity logging also requires clarification and is never silently saved as today's
completed activity. A raw model `clarify` response goes to the conversation responder, which can ask
for details naturally. Invalid clock/date/recurrence arguments on an actual action still block previews.
These checks do not promise support for every natural-language time expression or system notifications. Execution uses existing feature commands and the activity event/projection path;
replacing the inference model does not bypass those ownership or idempotency rules.

## Verification snapshot — 2026-10-13

Recorded results after the clarification-card regression fix:

- Final focused Android-host shared/native-adapter regressions: **139 tests, zero failures/skips**.
  Focused iOS Simulator AI/projection tests before the last count-frequency guard: **135 tests,
  zero failures/skips**; the final full iOS suite below covers that additional guard.
  Native package/schema checks (13) and router checks (7) passed.
- Backend focused tests and a real disposable PostgreSQL concurrency/replay/isolation/rollback
  task-XP test passed. Full Go and race suites each passed **116 top-level tests / 257 cases**,
  zero skips/failures; `go vet ./...` passed. Independent bounded backend review found no new defect.
- KMP device/Simulator frameworks, Android APK, and native iOS device/Simulator unsigned Xcode
  builds succeeded. Swift compiled against real exported KMP request/schema ports, not only a stub.
  Earlier signed builds failed because Finder metadata reappeared on the generated app bundle.
  The final generated Simulator app was staged without that metadata, signed ad hoc, installed and
  launched via `simctl`. This proves installation/startup, not the interactive flows.
- The final unfiltered shared run for this regression passed: **Android 582 tests and iOS 600 tests**, zero
  failures/errors/skips in both XML reports. This supersedes the earlier failed snapshot. Concurrent
  unrelated repository edits were preserved; the clarification fix is not credited for other suites.
- Mac experiments using the actual production interpreter prompt plus clock/date-constrained
  schema returned create_task at 22:00 for the Uzbek keywordless reminder with 0.8B, 2B and 4B.
  The 2B classified the original surah recommendation as `none`, allowing the chat responder.
  Public-source grounded 2B/4B prose used real catalog names; 4B also gave correct ayah counts.
  These are specific regression examples, not a general language-quality certification or a phone
  performance benchmark. Generative behavior still needs a larger Uzbek Latin/Cyrillic evaluation.
- The main clarification-fix build installed and launched on the connected iPhone 14 Pro.
  The later count-frequency guard build was signed/verified but phone installation failed with
  IXRemoteErrorDomain 6, then CoreDevice 4016. The latest guard is not claimed installed.
  That phone reports iOS 27;
  neither that observation nor a build verifies the user's stated iOS 18 device.
  Android physical inference and Apple's eligible system-model generation remain unverified.
- The Mac is now unlocked; Mirroring displayed the phone's Today screen. Coordinate input fails
  with CUA -10005, so phone Coach flows remain unverified. A fresh isolated Simulator preserved
  existing devices' data. An empty-entitlements staged app failed its Keychain probe (-34018).
  Later manual signature attempts installed but failed to spawn (POSIX 3). Xcode emits separate
  simulated entitlement data; those manual attempts did not establish a working launch.
  A standard signed Xcode build encountered a concurrently added Widget initializer error, which
  concurrent edits fixed; subsequent builds fail Widget CodeSign due recurring Finder metadata.
  No Coach Simulator flow is claimed. Artifacts/logs are under `clarification-repro/{simulator,device}`.
- Localization catalogs have identical **2,253 key sets**; diff whitespace checks passed.

Evidence logs are under `.build/ai-provider/`: `final-verified-build.log`, `ios-ai-tests.log`,
`native-verified-checks.log`, `xcode-{simulator,device}-verified.log`, `backend-task-{all,race,vet}.log`,
`evaluation-production-*.log`, and `all-shared-build.log`.
Latest regression evidence is under `.build/ai-provider/clarification-repro/`: focused/platform,
full shared/backend and Xcode logs plus actual 0.8B/2B model before/after outputs. Both models route
the screenshot's personal-surah question to `none`, the family-call task to social at exactly 19:00,
and the untimed daily reading request to `create_habit`/reading after the fix. These are bounded
regressions, not a general model-quality certification.

The bounded backend change gives future versioned task completions 5 XP once per source task;
creation/edit/deletion/undo earn none. Historical daily XP is preserved; repair of old completion
facts may add a task award alongside an old daily award. Historical reconciliation, legacy
pre-envelope source identity, repeated-task activity calendar parity and other feature reward rules
remain separate work. Do not claim universal server/offline streak parity.

Three injected executable Xcode rules/phases were removed without execution. After restoring the
writable flag, an unknown writer reintroduced another phase named Compile Code Assets. Evidence is
retained in `.build/ai-provider/evidence/unsafe-project-third-reintroduced.pbxproj.txt`. The project
file is now deliberately immutable (`uchg`) to prevent further file writes during quarantine. The
final scan passes with only the documented Kotlin phase. Stop the unknown writer before restoring
normal project editing; this is a release blocker. The manual hook scanner checks the exact
documented Kotlin phase before builds. Clean source and a passing scan
are evidence about those files, not proof of host trust; hook recurrence blocks release work.

## Private storage and personalization

Chat payloads use AES-256-GCM with fresh random nonces and a versioned authenticated context.
Android keys stay in AndroidKeyStore. iOS uses CryptoKit with a Keychain key marked
`WhenUnlockedThisDeviceOnly`, with synchronization disabled. Encryption/decryption failures are
fail-closed: there is no plaintext fallback. Keys are separate from authentication tokens.
Device backups cannot make encrypted history readable on another device; migration requires a
separately designed, user-authorized encrypted export flow.

Before opening the iOS database, the native host excludes Documents and Application Support from
iCloud backup and applies `completeUntilFirstUserAuthentication` file protection to those directories
and existing descendants. If configuration fails, it shows a localized retry page before creating
the database. These OS file-protection attributes do not turn existing tables into SQLCipher tables.

Physical-device key lifecycle tests are still a release check: verify a save/relaunch/read cycle,
device lock behavior, ciphertext tamper rejection, reinstall behavior and unavailable-key handling
on Android and iOS hardware. Common tests with an injected cipher validate repository fail-closed
behavior but do not prove AndroidKeyStore or iOS Keychain behavior on a physical device.

The native LLM adapters perform inference; they do not fine-tune the base model on private chats.
Database-grounded retrieval and the app's locally trained prediction parameters are distinct from
base-model training. Shipping fine-tuned weights or LoRA adapters would require a versioned,
evaluated model artifact, source/consent checks and its own release process. Do not label retrieval
or incremental prediction training as LLM fine-tuning.

## Primary references

- [LiteRT-LM Kotlin API](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.17.0/docs/api/kotlin/getting_started.md)
- [LiteRT-LM source and license](https://github.com/google-ai-edge/LiteRT-LM)
- [Google model directory](https://huggingface.co/litert-community)
- [Gemma 4 model card and Apache-2.0 license](https://ai.google.dev/gemma/docs/core/model_card_4)
- [Qwen3.5-2B model card](https://huggingface.co/Qwen/Qwen3.5-2B)
- [llama.cpp XCFramework integration](https://github.com/ggml-org/llama.cpp/blob/master/docs/xcframework.md)
- [Apple SystemLanguageModel](https://developer.apple.com/documentation/foundationmodels/systemlanguagemodel)
- [Apple supported languages](https://developer.apple.com/documentation/foundationmodels/supporting-languages-and-locales-with-foundation-models)
- [Apple response streaming](https://developer.apple.com/documentation/foundationmodels/languagemodelsession/streamresponse(to:options:))
