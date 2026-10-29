# TafakkurAI local AI

The Android and iOS hosts run with `LocalOnlyMode.enabled = true`. The app opens a persistent
local profile without a backend login. An existing device profile and its records are retained.
The backend HTTP client blocks transport even if an old authentication token remains; sync
capture and uploads are disabled. Public recitation downloads are a separate, explicit feature.

## Implemented paths

- Chat: SQLDelight history with authenticated encrypted payloads, bounded to the newest 100
  messages per local profile. Only native on-device models generate free-form replies. Missing
  or unsupported models produce clearly labelled local retrieval, never a pretend LLM reply.
- Qur'an: all 114 surahs / 6,236 Arabic ayahs packaged verbatim from Tanzil v1.1. Exact verse,
  surah-name and lexical search return source coordinates and attribution. Religious responses
  render source text rather than model-written scripture or fatwas. Full translations,
  transliterations, tafsir and semantic embedding models are not bundled. Existing English
  excerpts are explicitly limited; unavailable languages stay unavailable.
- Learning: the learning tab uses the existing local Qur'an-meaning, hadith, Arabic and imported
  flashcard stores. Starts and reviews use the existing transactional source-write/activity-event
  path. The local prediction repository reads actual grades and scheduled review dates, orders
  due/low-recall sources, and provides source provenance. Reading alone never proves memorization.
- Personalization: off by default. Settings can fit a small regularized logistic recall model
  from at least 12 recorded graded reviews, entirely on the device. Validated API Hifz
  grades already stored in the activity ledger are included without creating review rows.
  Native review rows deduplicate matching grades and own their current schedules; later
  removal/clear facts retire API evidence. Settings show available and missing result counts.
  Fitting is bounded, cancellable and explicit;
  it does not run an unattended battery-intensive task. Model versions and temporal validation
  errors are stored encrypted. Changed history marks old estimates stale. Clearing AI memory
  removes fitted parameters and returns to source-based review guidance. No full LLM fine-tuning,
  automatic background training or fabricated daily-goal predictions are implemented.
- Progression: XP, level, streak and today's streak risk are derived from the immutable local
  activity ledger, including records beyond its in-memory window. Semantic activity keys prevent
  repeated toggles/replays from awarding again. There is no second mutable XP balance.
- Privacy: AI tables are excluded from generic sync. Android backup/transfer rules exclude app
  data; iOS excludes private directories from backup and applies system data protection.
  Profile reset removes local account tables and in-memory chat state without contacting a server.
  The reset confirmation explicitly states there is no server backup.

## Run and configure

Normal project commands still apply (`:androidApp:assembleDebug` or the iOS Xcode app target).
Before every build, inspect Gradle files and the Xcode project: only the documented Kotlin
framework build shell phase is permitted. No model-download build hook was added.

See [native model setup](ON_DEVICE_MODELS.md) for Android `.litertlm` weights/descriptor placement,
model licenses and device limits. iOS selects the optional Core AI provider on iOS 27 when the
Apple package and a valid local model are bundled, then the system Foundation Models provider.
See [Core AI–KMP setup](CORE_AI_KMP.md) for the Xcode 27 package, model requirements and current
verification boundary. Hardware, OS, model availability and language support determine generation.
No Android model weights are included. There is no model selector for packages that do not exist.

See [Qur'an source documentation](quran/README.md) for corpus attribution, exact content and licenses.
See [verification results](on-device-ai-verification.md) for executed tests and remaining device checks.

## Deliberate limits

Existing non-AI SQL tables retain their prior SQLite storage format. OS file encryption/backup
protection and encrypted AI payloads are implemented; a whole-database SQLCipher migration is not.
There is no claim of subsecond search or 3–8 second generation: release latency, thermal behavior,
base-model quality and physical-device key lifecycle must be measured on the chosen hardware/model.
Cloud feed publication is unavailable in local mode; the corresponding tab opens private local
relationship tracking. Original server code is retained behind the runtime policy for other builds.
