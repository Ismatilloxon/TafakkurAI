# Backend release readiness — 2026-10-13

The user approved public release using the existing Oracle host, Google/Apple login,
backend sync, privacy/help and deletion of local/server account data. Phone-number
login is disabled by default. This document separates implemented source changes
from deployment and provider verification that have not happened.

## Implemented account contract

Every lifecycle request uses `Authorization: Bearer <original access token>` and a
nonzero UUID `Idempotency-Key`. The client stops sync before requesting deletion,
preserves that original token/key privately for recovery, and never automatically
refreshes or switches accounts while a deletion outcome is uncertain.

| Method/path | Body | Successful response |
| --- | --- | --- |
| `DELETE /v1/me` | `{"confirmation":"DELETE"}` | `{status, request_id, deleted_at, apple_revocation_required}` |
| `GET /v1/me/deletion` | None | The same receipt, with external cleanup status updated |
| `POST /v1/me/deletion/cancel` | `{"confirmation":"CANCEL"}` | `{status:"cancelled", request_id}`; if deletion already committed, the original full receipt |

`request_id` is the canonical UUID idempotency key. `deleted_at` is the first
deletion transaction's UTC RFC3339 timestamp and remains stable on replay. Deletion
status is `deleted` or `pending_external_cleanup`. Primary account data is already
erased in both states; pending means avatar cleanup or captured Apple-token
revocation still needs retry. A legacy Apple account without a revocable token can
return `deleted` with `apple_revocation_required:true`: account data is erased but
the user must revoke the old Apple grant manually. The UI must preserve that warning.

Deletion requires an unexpired signed access token and a live user-bound server
session. The repository rechecks expiry after obtaining its user lock; operations
are bounded to 30 seconds. All general protected endpoints and refresh reject the
deleted sessions. Only receipt lookup/cancellation may verify an expired original
access token, for at most seven days after its expiry. These routes verify the
signature, issuer and access-token type and cannot grant normal product access.
Receipts bind the exact SHA-256 original-token proof, user, session and UUID. Raw
bearer tokens are never stored by the backend.

Cancellation takes the same transaction lock as deletion. If still authorized, it
persists a fence so a late request with that UUID cannot erase retained data.
Repeated cancellations return the same result. A delayed deletion of a cancelled
key returns `409 deletion_cancelled`. `404 deletion_not_found` from lookup does
**not** authorize the mobile client to unlock or wipe data; only confirmed
`cancelled` unlocks without wiping. Unknown/revoked authorization returns 401,
invalid confirmation/key 422, malformed JSON 400 and unavailable persistence 503.
Private responses are `Cache-Control: no-store`.

## Database and external cleanup

`internal/account/repo.go` deletes `users` inside one transaction after verifying
the session. Existing FKs cascade profile/interests, public posts and likes,
conversations/messages, trackers, gratitude including soft-deleted entries,
sleep/settings/routine marks, prayer completions, Qur'an memorization,
lesson completions, generic sync event/state projections, XP/award/streak ledgers,
OAuth states, Apple credential source rows and **all** authentication sessions.
The transaction also removes identity-associated OTP/Telegram confirmation codes
and decrements like counts on surviving users' posts.

The same transaction records a minimal receipt and copies only authenticated Apple
ciphertext into a durable cleanup outbox. No private activity is copied into the
receipt. Completed receipts and cancellation fences expire after seven days;
pending external jobs retain the minimum identifiers/ciphertext until completed.
The receipt is a privacy lifecycle record rather than an XP-awarding activity:
deletion erases the user's activity ledger and its read models together.

`internal/media/account.go` lists and removes all versions/delete markers below
the exact `avatars/<user UUID>/` prefix, including old orphaned replacements.
Every returned key must remain within that prefix; provider avatar URLs are not
deletion targets. The worker waits one minute before media cleanup, while uploads
are bounded to 30 seconds, so in-flight uploads cannot recreate deleted media.
Failed operations remain durable and retry with a one-minute backoff. Worker
ownership/cancellation is explicit and PostgreSQL closes only after it stops.
New photo responses use `private, no-store`; previously cached immutable public
avatars require provider/CDN purge if any were uploaded under the old policy.

Required S3 permissions include `ListBucketVersions`, `DeleteObject`, and
`DeleteObjectVersion` for the owned avatar prefix. Missing storage configuration
does not mark a recognized historical owned photo as erased. Origin deletion does
not claim to erase screenshots or independent copies held by other users.

## Apple authentication and phone-login change

`POST /v1/auth/session` accepts additive `authorization_code` for Apple. Modern
Apple sign-in requires the native ID token and fresh code. The backend verifies
the native token, exchanges the code with Apple, verifies the exchanged ID token
again, and requires identical provider subjects. The refresh token is stored with
AES-256-GCM authenticated encryption bound to the user UUID. The deletion service
consumes a provider-cleaner interface; only auth decrypts and calls Apple's revoke
API. Successful revocation deletes the copied credential and clears the warning.
Upstream errors are reduced to safe typed errors; credentials never reach logs.

For production Apple login the operator must supply `APPLE_BUNDLE_ID`,
`APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY_PEM` (Apple P-256 private key),
and independent `APPLE_TOKEN_ENCRYPTION_KEY` (64 lowercase hex characters).
Production configuration fails closed if signing/encryption settings are missing.
The encryption key must differ from `JWT_SECRET`; retain it securely through
backups and do not rotate it without re-encrypting source credentials and pending
outbox records. Signing secrets use short ES256 JWTs; no private key is sent to Apple.
Only environment names/examples were added; **no real secrets were configured**.

`PHONE_LOGIN_ENABLED` defaults to false. Public OTP start and `provider:"phone"`
session creation return `403 phone_login_disabled` before any OTP/SMS work. Existing
phone-account data and authenticated verified contact-attachment endpoints are
preserved. Google and Apple email-based authentication remain the intended release
methods. Telegram's existing server configuration was not removed in this scope.

## Data-transfer inventory for the privacy disclosure

| Data/path | Current implementation and recipient |
| --- | --- |
| Account identity | Google/Apple provider subject and available email/name/avatar; account/profile stored in Oracle PostgreSQL after verified login. Google browser scopes are `openid email profile`; no Drive/Gmail access. |
| Apple credentials | Authorization code exchanges and revoke requests go to `appleid.apple.com`; server refresh tokens are encrypted in PostgreSQL and the deletion outbox. |
| Journals, gratitude, finance, habits, learning, spiritual activities, plans | Generic sync can send feature payloads/activity events to the developer backend. `SyncSchema.kt` discovers most local tables by default; cloud sync must not be described as AI-only or as end-to-end encryption. Finance payloads exist in the generic JSONB state/tracker even without a dedicated bank integration. |
| Health/sleep | iOS injects `HealthKitSleepBridge`, reading sleep only after permission; manual sleep is also real source data. Android defaults to `NoOpHealthSleepBridge`; do not claim Health Connect collection. Sleep can enter backend sync when cloud mode is enabled. No backend HealthKit credential exists. |
| Prayer location | Platform coordinates feed local prayer calculation. Prayer completion APIs/schema can additionally store coordinates when supplied; verify the final client payload before claiming location never leaves the device. |
| Local AI | AI conversation/preference/fitted-model tables and imported vocabulary source text are excluded from generic sync. Local native inference does not use Anthropic. |
| Cloud coach, if explicitly enabled | `internal/coach` sends the user message and the latest 20 conversation messages to `api.anthropic.com` and persists conversation text. It does not independently read health/finance/journal repositories. Missing Anthropic configuration returns 503 before persistence/SSE. Its activation needs a truthful disclosure/consent path; backend login does not itself authorize cloud-AI transfer. |
| Profile photos | Uploaded original JPEG/PNG bytes (which may contain metadata) go to configured S3 storage and receive a public object URL; local private photo cache is excluded from generic sync. Storage/operator configuration must match disclosures. |
| Qur'an text | Production DI currently binds `BundledQuranRepository`; dormant `api.alquran.cloud` / `api.quran.com` implementations are not evidence of active transfers. |
| Qur'an audio | Explicit playback/download requests go to `everyayah.com`, revealing IP/network metadata plus requested reciter/verse coordinates. No Tafakkur JWT or private profile is attached. Verify provider retention before asserting no third-party collection. |
| External citations | User-opened Qur'an/hadith source links can open `quran.com` / `sunnah.com` in the system browser. |
| Optional contact verification/Telegram | Twilio receives an OTP recipient number/code only when contact verification is configured. Telegram bot login can receive Telegram ID, name, username and user-shared contact number; these are separate from public phone OTP login. |

Before the user's approved cloud change, `LocalOnlyMode.enabled=true` blocked user
APIs before transport and disabled sync capture/uploads. The root integration now
owns switching that policy and ensuring local/server identity separation; this
audit does not treat the old local-only behavior as the public release disclosure.

## External release gates still requiring evidence

1. Apply migrations 0017–0019 with the existing Oracle deployment process before
   the new binary. Do not roll back to a stateless-session binary or drop pending
   external cleanup/cancellation tables. No production deployment was performed.
2. Configure Apple capabilities/keys and perform a real Apple login, encrypted
   credential save, deletion and provider-revoke test on the intended bundle ID.
   Fake-provider tests establish protocol handling, not production access.
3. Complete Google OAuth production branding/privacy/terms URLs and real login
   verification. Earlier `AUTH_ROLLOUT.md` evidence recorded External/Testing and
   blank public URLs; it is not proof of current production readiness.
4. Host an actual public privacy policy/help resource with the real developer
   identity and support channel. No backend legal route existed before this work;
   a separately hosted website is valid. Store disclosures must cover actual cloud
   sync and optional third parties, including provider retention.
5. Google requires an external deletion request resource for app accounts. A public
   form/email may initiate a request, but account ownership must be verified before
   invoking protected deletion. No anonymous destructive endpoint was added.
6. Verify media permissions/retention and any old CDN cache purge, database backup
   retention and restoration procedure. `ops/backup-postgres.sh` has a default
   seven-day setting with daily integer-day `find -mtime +7` pruning; do not promise
   exact seven-day erasure without adjusting/verifying actual archive retention.
   Optional off-host bucket lifecycle is not established by the backup script.
   Restore procedures must reapply later confirmed deletion requests so deleted
   users are not resurrected. A local reset does not erase historical server data.
7. If public Thoughts/UGC or cloud generative AI becomes enabled, complete its
   separate moderation/reporting/consent requirements. `feed/handlers.go` initially
   supported publish/like only; this backend scope did not add those features.

Operational positives are source evidence, not a live certification: HTTPS origin
validation, production wildcard-CORS rejection, private Docker database networks,
separate migration/runtime roles, revocable database sessions, request/DB/provider
timeouts, health/readiness probes and sanitized path-only request logs exist.
Ignored `.env*` files are untracked; this work did not print secret contents.

## Verification

All compilation/test commands run only after `tools/check_release_safety.py`
passes. The recurring unrelated Xcode hook/build-rule writer remains a root-owned
native release blocker; Go tests do not evaluate Xcode phases. See
`.build/store-release/backend-*.json` / `.log` for exact executed results.

Focused suites verify HTTP confirmation/key boundaries, wrong-owner/tampered Apple
ciphertext, exchanged-subject substitution, ES256 exchange/revoke forms, disabled
phone login without SMS, worker cancellation, versioned media prefix ownership,
real PostgreSQL cascade/session revocation, surviving like-count correctness,
rollback, concurrent idempotent deletion, external retry, expired receipt recovery
and cancellation fences. Full untagged PostgreSQL auth/deletion tests use isolated
schemas in the local database. Docker-backed tagged suites need a running daemon;
the current Docker socket is unavailable. Final full/race/vet counts are reported
to the root after the last cancellation changes, not inferred from earlier passes.

Policy references verified on 2026-10-13:

- [Apple account deletion](https://developer.apple.com/support/offering-account-deletion-in-your-app/): remove associated data and support provider-token revocation for Apple accounts.
- [Apple TN3194](https://developer.apple.com/documentation/technotes/tn3194-handling-account-deletions-and-revoking-tokens-for-sign-in-with-apple): missing historical credentials do not justify retaining the app account; explain manual authorization revocation.
- [Apple token exchange](https://developer.apple.com/documentation/signinwithapplerestapi/generate-and-validate-tokens) and [revocation](https://developer.apple.com/documentation/signinwithapplerestapi/revoke-tokens): official endpoints/form contracts.
- [Google account deletion](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en): in-app and externally accessible request paths, associated-data removal and transparent retention.
- [Google Data safety](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en) and [Apple App Privacy](https://developer.apple.com/app-store/app-privacy-details/): local-only processing differs from off-device transfers; label the actual released behavior.
