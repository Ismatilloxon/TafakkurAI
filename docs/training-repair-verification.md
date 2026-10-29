# Recall training repair — 2026-10-13

## Verified causes and changes

Backend API Hifz reviews publish `hifz/ayah_reviewed` immutable facts with complete numeric
review properties. Sync stores those facts in `activityEvent`; the original training reader
read only feature review tables. The new read-only bridge validates API source/schema, UUID,
exact ayah reference, rating, review timestamp and finite schedule, then includes those grades
in the same local training history. Existing synced facts work without another network pull.

Owner/date filtering excludes other accounts and future facts. Native review rows take priority
over an API grade for the same reference and instant; native cards own their latest schedule.
Semantic replays count once, conflicting event grades fail closed, and later ayah/surah removal
or clear events retire older API evidence. Removal wins equal-time query-limit ties. Reads
create no cards, reviews, schedule counters, XP or sync outbox entries. Fitted encrypted weights
remain device-private. No backend API or data migration changes are needed.

Settings refresh previously advanced the privacy epoch during an active fit, discarding both
its result and the final loading reset. Refresh now uses its own request generation; opt-in
loads current counts immediately. Privacy changes, cancellation and reset still reject late
results, and training remains manual. All four languages show sample counts and the 12-result
minimum; storage failures do not falsely claim the user's history is empty.

## Verification

- Build-hook scans passed before the executed builds.
- `go test ./...` passed in `backend/`.
- Focused Android-host regression classes: 38 tests, zero failures/errors/skips.
- Focused iOS Simulator regression classes: 49 tests, zero failures/errors/skips.
- Full shared suites passed: Android-host 582 tests and iOS Simulator 607 tests;
  zero failures/errors/skips on both platforms.
- All four catalogs contain the same 2,253 keys; key/placeholder parity tests passed.
- Independent QA reviewed the event contract, merge, privacy/lifecycle paths and regression tests.

Logs and test XML are in `.build/training-repair/`.

## Boundaries

This is recall prediction training, not LLM fine-tuning. Ungraded prayer, sleep, gratitude,
reading/start or other activities cannot become fabricated recall labels. API-only grades
can inform exact-source recall and due estimates; this repair does not restore missing backend
cards into the Hifz management UI. The pre-existing native remove/re-enroll path retains old
review rows; the new API deletion filter does not change that native behavior.

Simulator is booted and available to `simctl`, but CUA could not bind either its name, bundle ID
or the Xcode Simulator app path. Interactive controls/layout, VoiceOver and physical-device
verification are unverified. No updated app was installed on the user's phone or deployed.
The repository's existing local-only transport policy is unchanged.
