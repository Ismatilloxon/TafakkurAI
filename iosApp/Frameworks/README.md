# Reviewed local inference dependencies

`llama.xcframework` uses llama.cpp release **b11425**, source commit
`e117148a41d8e9bedb72e4c6c3f003ab0fe7f857` (MIT, see `LICENSE.llama.cpp`).
The official [release archive](https://github.com/ggml-org/llama.cpp/releases/download/b11425/llama-b11425-xcframework.zip)
has SHA-256 `7f62c587764bc1da1dc8b891c0a9c7a5a2d0e8bd9e10b34e80492ceaddc15a9f`
and contains the unchanged iOS device and macOS slices. Its framework minimum is iOS 16.4;
the application supports iOS 18.0 and later.

The additional `ios-arm64-simulator` slice was compiled manually from the same official
source commit with Apple Clang/Xcode 27 and verified Kitware CMake 4.1.2, targeting
iOS Simulator 18.0. This slice uses CPU and Accelerate. Common utilities, tools, examples,
tests, server, subprocess support, OpenSSL, Metal, OpenMP, KleidiAI and remote-capable
GPU backends were disabled. The project has no hook for downloading or building this
dependency. Simulator inference performance does not predict iPhone performance.

## Model package

The app includes `iosApp/iosApp/TafakkurGGUFModels` as a folder resource. The reviewed
`tafakkur-models.json` defines exact file sizes, hashes, supported locales, context bounds,
physical memory floors, process memory headroom and deployment ranks. Availability checks
are lightweight; each inference verifies the entire selected GGUF SHA-256 off the UI thread.
The package loader rejects unsafe paths, symbolic links and unreviewed chat templates.

| Model | Artifact source | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| Qwen3.5 2B Q4_K_M | [unsloth/Qwen3.5-2B-GGUF](https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/tree/f6d5376be1edb4d416d56da11e5397a961aca8ae) | 1,280,835,840 | `aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223` |
| Qwen3.5 0.8B Q8_0 | [ggml-org/Qwen3.5-0.8B-GGUF](https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/tree/8fea620810c4afa23dd6443f999a48574c1611a3) | 833,592,096 | `37ae482d336108d23516fa35e8e0c4126688d81018b87178a18d752a1357814f` |

The optional Qwen3.5 4B Q4_K_M package is staged at `.build/ai-provider/quality-model/`, not in
the default app bundle. Its [pinned source](https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/tree/e87f176479d0855a907a41277aca2f8ee7a09523)
contains 2,740,937,888 bytes with SHA-256
`00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4`.
The default manifest describes it for optional deployment; a missing GGUF cannot be selected.

Run `python3 scripts/provision_on_device_models.py ios-model` or `ios-light-model` explicitly
to prepare the two default files. `ios-quality-model` stages the optional 4B package; `ios-runtime`
stages the reviewed framework archive. The provisioner verifies pinned sizes and SHA-256 before
renaming completed files, and never executes downloaded code. No Gradle/Xcode hook or app runtime
calls it. Adding an optional weight to an app package remains an explicit packaging decision.

These weights use Apache-2.0. The declared language support and deployment ranks are
configuration policy; they do not establish an Uzbek quality or iPhone performance benchmark.
Do not replace artifacts with unverified similarly named files.

## Provider policy

The shared domain depends on `OnDeviceLanguageModel`; the iOS host installs one injectable
`IosLanguageModelBridge`. `AppleLanguageModelRouter` takes provider candidates and selects
the highest ranked ready provider for the requested locale. Each GGUF is a separate provider.
Ranks are 400 for the optional 4B model, 300 for eligible Apple Foundation Models, 200 for 2B,
140 for optional Core AI and 80 for 0.8B. The iOS 18 path uses custom GGUFs; upgrading the
application's OS floor is not required to run them. The optional 4B model requires 8 GiB physical
RAM and 3.5 GB process headroom.
Qwen 2B requires at least 6 GiB physical RAM and 2.3 GB actual process headroom. Qwen 0.8B
requires at least 4 GiB physical RAM and 1.5 GiB process headroom. Thermal constraints also
affect admission. Apple Foundation Models is eligible only on iOS 26+ when the system model
is ready and explicitly supports the requested locale. Apple's current locale list does not include
Uzbek; installing iOS 26/27 alone does not provide model eligibility or Uzbek support. CoreAI remains optional on iOS 27+
only with its actual framework, package and embedded tokenizer available.

Failures before the first output snapshot can select another eligible local provider. An invalid
provider stays quarantined until `resetProviderFailures()` or app restart; transient failures
are quarantined for 30 seconds. After any snapshot, failure never replays the request with
another provider. Native GGUF requests share one serial queue, release context/weights after
each request and stop observer delivery when cancelled. There is no cloud fallback, tokenizer
download, telemetry of prompts or model-provided executable code.

The reviewed Qwen3.5 text chat template uses `enable_thinking=false`. Context admission
uses the model's actual tokenizer; input plus output must fit the manifest's token limit.
Output is bounded to 768 tokens and 16,384 characters. `ACTION_JSON` derives a structural GBNF
grammar from the shared per-request `OnDeviceActionSchema.forFacts`; Foundation Models derives
a dynamic schema from the same contract. `LocalTemporalFacts` supplies `VerifiedClock`: an exact
time constrains output, no time forbids invention, and ambiguous time requires clarification.
Shared decoding/domain commands still enforce date validity, numerical
ranges, categories and cross-feature event behavior before any previewed action is executed.

## Native verification tools

`scripts/evaluate_on_device_model.swift` compiles with `LocalGGUFModelPackage.swift`,
`NativeActionSchema.swift`, `LlamaInferenceSession.swift` and the pinned macOS framework slice.
It prints answers only for explicitly supplied evaluation prompts, and uses the exact app runtime.
`iosApp/Tests/LocalModelPackageChecks.swift` covers package integrity, cancellation, symbolic
links, malformed manifests and both schema converters; passing the verbatim shared schema as
its first argument checks the full six-action schema. `ProviderRouterChecks.swift` checks
ranking, pre-output failover, quarantine/reset, cancellation and prevention of replay.
Run `sh scripts/check_native_ai.sh` to repeat these checks offline. Router tests use a type-only
stand-in for the exported shared bridge on macOS; the iOS app build verifies the real KMP bridge.

## Verification update — 2026-10-13

Native package/schema checks (13) and router checks (7) passed. The actual native Swift sources
compiled against the shared framework; raw Xcode builds then failed at final app signing because
Finder/resource-fork attributes reappeared. Subsequent unsigned targets built successfully and the
final staged Simulator app installed/launched. Interactive flows remain blocked by the locked Mac;
physical installation failed (CoreDevice 4016). The development toolchain saw an iPhone 14 Pro on
iOS 27.0; it has not verified the user's stated iOS 18 environment.

A supplied keyword-free Uzbek request produced a `create_task` with local date `2026-10-13`
and verified time `22:00` on both 2B and optional 4B in the macOS evaluator. Titles still retained
some request/time wording. This establishes fidelity for that example only; the macOS timings
and constrained output do not establish iPhone performance, general Uzbek quality or the best
model. See [shared and platform verification](../../docs/ON_DEVICE_MODELS.md#verification-snapshot--2026-10-13)
for the passed focused run and unresolved full-suite failures.
