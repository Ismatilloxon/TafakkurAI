# Core AI → Swift → Kotlin Multiplatform

`AppleLanguageModelRouter` is installed in `iOSApp.init` through `IosAiCapabilities`. It chooses a
ready provider by explicit deployment rank and request-locale/device admission. The shared
`IosOnDeviceLanguageModel` keeps the existing `OnDeviceLanguageModel` port: availability,
cumulative response snapshots, typed failures, cancellation and serialized requests. Shared chat,
Qur'an and learning code does not need Core AI or Swift dependencies.

The application retains iOS 18.0 support through the pinned llama.cpp executor. Its default
custom packages are Qwen3.5-2B Q4_K_M (rank 200) and Qwen3.5-0.8B Q8_0 (rank 80). The optional
Qwen3.5-4B Q4_K_M is staged outside the default app bundle (rank 400). Foundation Models has
rank 300, but only becomes ready on iOS 26+ eligible devices and supported locales; Uzbek is
currently absent from Apple's supported-language list. Core AI is an optional rank-140 executor,
not a prerequisite for the iOS 18 path or evidence of better model quality. See
[native model setup](ON_DEVICE_MODELS.md) and [model package provenance](../iosApp/Frameworks/README.md).

The native Core AI provider is real code using Apple's documented
`CoreAILanguageModel(resourcesAt:kvCacheStrategy:)` followed by `LanguageModelSession` and
`streamResponse`. Its compile condition requires `CoreAI`, `CoreAILanguageModels` and
`FoundationModels`; its runtime condition requires iOS 27. A missing SDK, module, packaged model
or supported locale keeps the existing system-model/local-retrieval fallback available.

## Earlier SDK 26 verification record (retained)

The earlier verification used Xcode 26.6 and the iOS Simulator 26.5 SDK. That SDK has no CoreAI
framework. It compiled/exercised the router and fallback path, but **could not compile or execute
the Core AI branch**. No exported `.aimodel` weights were present. That build and mock tests
did not establish Core AI inference on iOS 27 hardware.

## Verification update — 2026-10-13

Xcode 27 was used for the additional llama.cpp Simulator slice and the current native Swift
compilation. That does not establish a configured CoreAILM package or usable exported Core AI
model. The real app's Swift/KMP sources compiled, but the raw Simulator/device Xcode builds failed
at final signing because Finder/resource-fork metadata reappeared on generated app bundles.
Subsequent unsigned builds passed on both targets; the final staged Simulator app installed/launched.
Interactive flows remain blocked by a locked Mac, and physical installation failed (CoreDevice 4016).

The toolchain observed a physical iPhone 14 Pro on iOS 27.0. This is an observed development
device, not verification of the user's stated iOS 18 environment or Apple model eligibility.
Native package/schema checks (13) and router checks (7) passed; stand-in macOS bridge tests
do not establish full iPhone inference. The focused shared checks passed, while the full shared
run retains failing feature and sync tests. See [the dated verification snapshot](ON_DEVICE_MODELS.md#verification-snapshot--2026-10-13).

The current action request carries `OnDeviceActionSchema.forFacts` and bounded `VerifiedClock`/`VerifiedDate` facts
from user text. Each native executor constrains output using that same per-request contract;
shared decoding and domain validation still precede preview/execution. Provider admission,
package validation, generation and domain commands are separate responsibilities. This allows
executor/model replacement without putting native frameworks or model persistence in domain code.

## Enable the Core AI provider with Xcode 27

1. Use Xcode 27+ and an iOS 27+ target/device for the Core AI build. Apple's current package itself
   declares iOS 27 as its minimum; do not force that package into the existing SDK 26 build.
2. Add Apple's package `https://github.com/apple/coreai-models` in Xcode, pin **0.2.0**, and attach
   its **CoreAILM** product to the iOS app. The Swift import module is **CoreAILanguageModels**.
   This is an optional SDK 27 integration step, not an added download/build hook. Keep the existing
   SDK 26 configuration for older-OS distribution until the minimum deployment target is changed
   deliberately. On an iOS 27 build, the system Foundation Models fallback still applies when a
   packaged model is absent or unsuitable for the requested language.
3. Follow the chosen model's export recipe from that same Apple package, using an authorized
   local model source and an **iOS** export. Use a small quantized model and export at most 4096
   context tokens. Keep `metadata.json`, all `.aimodel` assets, `tokenizer/tokenizer.json`,
   `tokenizer/tokenizer_config.json` and every other required resource together. This adapter
   requires a nonempty string `chat_template` in the tokenizer configuration; configurations
   containing named template arrays must be converted to the intended single template first.
   Evaluate that template with both system and user roles for the chosen model before release.
   Presence and integrity checks cannot prove template semantics: the upstream 0.2.0 wrapper
   falls back to concatenated text if applying a template fails.
4. The metadata must be version `0.2` with `language.embedded_tokenizer=true`. The adapter checks
   `LanguageBundle.hasEmbeddedTokenizer` before constructing the model. This prevents Apple's
   package from taking its otherwise available Hugging Face tokenizer-download fallback.
5. Run the repository's explicit local manifest command, supplying the model's real ID/revision,
   license/notice reference and only languages evaluated for that exact model:

   ```sh
   python3 scripts/prepare_coreai_manifest.py path/to/exported-folder \
     --model-id model-and-revision --license license-and-notice-reference \
     --languages en
   ```

6. Add the resulting folder to the app bundle as a **folder reference** named
   `TafakkurLanguageModel`, preserving relative paths. Include its generated
   `tafakkur-model.json`. The adapter checks every declared resource's SHA-256 and rejects
   undeclared files, symlinks, nonlocal paths and packages above 2 GiB. It requires at least 4 GiB
   device RAM, with a stricter minimum configurable in the manifest. These checks do not replace
   memory/latency testing on the intended device.

The app never exports, trains, downloads or executes scripts to obtain a model at build time or
runtime. `scripts/provision_on_device_models.py` is an explicit developer preparation command;
it checks revision-pinned artifact sizes/hashes and is not a Gradle/Xcode hook. Core AI conversion
and release review remain explicit preparation work. The runtime receives
bounded local context and no database write tools; generated actions still follow shared preview
and domain validation. Core AI output is streamed to KMP as cumulative user-facing text; internal
reasoning channels are not surfaced. Cancelling the KMP collector cancels the Swift Task and stops
response delivery. CoreAILM 0.2.0 starts an independent pipelined producer that does not observe
consumer cancellation; GPU work and its KV memory can continue until the bounded response-token
or context limit. Its public model API has no explicit cancel/unload operation. Consequently, a
new request after cancellation can briefly overlap that previous bounded native work. Physical
device validation must include cancellation under memory pressure; do not claim immediate GPU
abort or immediate KV-memory release.

## Simulator signing and private storage

Use a signed Simulator app when checking native encryption. `CODE_SIGNING_ALLOWED=NO` produces
a runnable app that cannot access this app's Keychain group (`errSecMissingEntitlement`, -34018).
The DEBUG-only native startup probe reports only `ok`/`failed` and Keychain status codes, never user
data, ciphertext or keys. The signed Simulator probe passed AES-GCM encryption and decryption.

On this iCloud-backed Desktop, Finder metadata can reappear on `.app` folders and block signing.
For generated artifacts only, copy the product with `ditto --norsrc --noextattr` to an extensionless
staging directory inside `.build`, sign that directory with Xcode's generated `.app.xcent`
entitlements, rename it to `.app`, then install using `simctl`. Preserve the Simulator's existing
app data. This is a local verification workaround, not a new Xcode shell phase.

## Primary sources

- [Apple: Core AI overview](https://developer.apple.com/core-ai/)
- [Apple: Running a Core AI model in a Foundation Models session](https://developer.apple.com/documentation/foundationmodels/running-a-core-ai-model-in-a-foundation-models-session)
- [Pinned Apple package manifest](https://github.com/apple/coreai-models/blob/0.2.0/Package.swift)
- [Pinned CoreAILanguageModel API](https://github.com/apple/coreai-models/blob/0.2.0/swift/Sources/CoreAILanguageModels/LanguageModel/CoreAILanguageModel.swift)
- [Pinned local-tokenizer behavior](https://github.com/apple/coreai-models/blob/0.2.0/swift/Sources/CoreAILanguageModels/Bundle/LanguageBundle.swift)
- [Pinned producer cancellation limitation](https://github.com/apple/coreai-models/blob/0.2.0/swift/Sources/CoreAILanguageModels/InferenceEngines/CoreAIPipelinedEngine.swift)
- [Local tokenizer configuration requirement](https://github.com/huggingface/swift-transformers/blob/1.1.0/Sources/Tokenizers/Tokenizer.swift)
