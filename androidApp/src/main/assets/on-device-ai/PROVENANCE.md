# Android local model

Gemma 4 E2B IT, the Google LiteRT Community CPU/GPU package, is pinned to revision
`b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1`.

- Source: https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
- File: `gemma-4-E2B-it.litertlm`, provisioned as `model.litertlm`
- Bytes: 2,588,147,712
- SHA-256: `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`
- License: Apache-2.0 (publisher model card)
- Runtime: `com.google.ai.edge.litertlm:litertlm-android:0.17.0`

The descriptor's `uz`, `en`, and `ru` entries select app languages from the model family's
advertised multilingual coverage. They are **not** a claim that TafakkurAI has evaluated Uzbek
Latin/Cyrillic or Russian on physical devices. Release quality, RAM usage, thermal behavior,
latency, and action accuracy remain subject to those measurements.

The official Google AI Edge Gallery lists an 8 GB device-memory minimum for this package:
https://github.com/google-ai-edge/gallery/blob/main/model_allowlists/1_0_15.json
TafakkurAI additionally requires Android 10/API 29, `arm64-v8a`, no low-memory signal, and at
least 2 GiB currently available RAM. The runtime itself has API 24 in its Maven AAR manifest;
that lower runtime floor does not change the app minimum. GPU initialization is attempted
first; a failed initialization falls back to CPU before a response is emitted.

No build script or app runtime downloads weights. This source directory contains the descriptor
and provenance only; the 2.59 GB weights are deliberately absent from base app assets. Explicit
private provisioning places `model.litertlm` and the descriptor in the app's
`noBackupFilesDir/on-device-ai/` directory. Until that happens Android honestly reports
`MODEL_MISSING`; there is no nonfunctional download button. The provider also supports copying
both files from approved bundled assets, verifies the checksum, and runs inference without
exposing any network API.
Chat encryption remains separate. No private KV cache is persisted.

This 2.59 GB package requires separate distribution review: a base APK/AAB of this size is
not an appropriate Google Play release. The staged `.build/ai-provider/android-model/` copy
is a development artifact, not a shipped base APK asset. A production asset-delivery or explicit
local-import flow must be reviewed before publishing. The provider can accept another licensed LiteRT-LM
package by replacing weights and descriptor; changing model sizes/languages requires repeating
the physical-device evaluation.
