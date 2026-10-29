# Auth rollout status — 2026-09-05

Production now contains the coach availability guard and session migration 0015.
Google Web OAuth credentials are installed. Mobile logout changes are in the local
Simulator build; no store release has been distributed.
A working health/readiness endpoint is not a working login.

## Telegram configuration update — 2026-09-05

The replacement bot token is now installed in the private local auth environment and
production environment. The historical missing-token notes below describe the earlier
rollout, not current configuration. No token values are recorded in this document.

- Telegram `getMe` verified `@tafakkur_ai_bot` before deployment.
- A database backup and private source/environment backup completed before configuration.
  The prior image is retained as `tafakkur-api:before-telegram-20260905`.
- Production now rejects login-code delivery outside the sender's own private chat.
  Both Caddy log filters remove `X-Telegram-Bot-Api-Secret-Token`.
- Backend focused tests, full tests, race tests and `go vet` passed before deployment.
- Deployment succeeded. Live `/health`, `/ready`, and `/v1/auth/telegram/bot` return 200.
- Telegram confirms the HTTPS webhook `/telegram/webhook`, zero pending updates and no
  reported delivery error at verification time.
- Physical iPhone Mirroring verified that bot information loads and the Telegram button
  opens `@tafakkur_ai_bot`. The phone subsequently displayed an authenticated app screen
  after user interaction; the agent did not observe the full code-redemption step.
  Provider configuration and webhook health alone do not prove login completion.

## Changes deployed (backend) and verified locally (mobile)

- `0015_auth_sessions` stores one server-owned session identifier, owner and absolute expiry.
  JWT access and refresh tokens refer to that session. Logout deletes only the caller's
  session, immediately invalidating both tokens and all access tokens refreshed from it.
  Other sessions are unaffected. The database stores no bearer token.
- Every protected request verifies that its session exists, belongs to the token subject,
  and has not expired. Cancellation propagates to the query. A session-store outage returns
  503, not 401, so the mobile client retains credentials for retry after connectivity returns.
- Google, Apple, phone and Telegram issuance all use the same session construction path.
- Mobile logout includes its bearer token on the first request. Public login endpoints still
  omit the bearer. Offline logout remains local/best-effort: remote revocation requires a
  successful server response; an unreachable server cannot revoke a session immediately.
- Coach without an Anthropic key returns JSON 503 before SSE or database writes. The service
  repeats this guard so non-HTTP callers cannot accidentally persist an unavailable request.
  This is a configuration check, not a guarantee of upstream provider availability.

## Deployment gate and compatibility

Apply migration 0015 before starting this API. **Existing JWTs lack `sid` and are rejected**;
users must sign in again. The session change was deployed after installing Google credentials.
A successful provider login is still pending; never label fake-provider integration tests
as production provider tests.

Take a backup and retain the previous image. Do not revert to a stateless-token binary after
users rely on logout revocation: that binary would ignore deleted session records. Fix forward
or invalidate the old signing key as part of a separately planned recovery.

Expired session metadata can be removed in bounded batches by an operator, without deleting
users or their activity. Do not remove live sessions as routine cleanup.

## Login method selected

The user selected Telegram/Google configuration on 2026-09-05. Device-only authentication
will not be implemented as part of this rollout.

- Telegram requires revoking the exposed bot token in BotFather and securely supplying the
  replacement. The ignored, mode-0600 `backend/.env.auth` file is prepared for entry.
- A dedicated Google Cloud project `tafakkurai` (display name `TafakkurAI`) was created.
  Billing was not enabled. The OAuth branding wizard is prepared as External/testing,
  with the signed-in account as support/contact email. The user approved the Google API
  Services User Data Policy and the OAuth configuration was saved successfully.
  The user approved creation of the Web client `TafakkurAI Production Backend`.
  Its credentials were validated against the project and exact callback, saved privately
  in ignored mode-0600 `backend/.env.auth`, and atomically installed on the VM.
- Google requires a Web application OAuth client with this exact redirect URI:
  `https://80-225-79-136.sslip.io/v1/auth/google/callback`.
- Scopes requested by existing backend code: `openid email profile`. No Drive/Gmail scope,
  service account, billing upgrade or mobile SDK is required by this implementation.
- Google client ID and secret stay on the backend. Mobile uses the system browser and polls
  the existing `/auth/google/start` and `/auth/google/poll` flow.
- Google client ID/secret are configured; the replacement Telegram token remains absent.
- Google console remains External/Testing. Publish is disabled with an incomplete-branding
  notice; homepage, privacy policy and terms URLs are blank. Do not claim verified branding.
  Google documents an exception for our exact basic identity scopes: test-user registration
  and seven-day authorization expiry do not apply. This does not replace a real login test.
  Source: https://support.google.com/cloud/answer/15549945?hl=en

## Current blockers

- SSH has been restored. OCI's existing TCP 22 rule was changed from `80.80.213.89/32`
  to the operator's current `84.54.73.29/32`. There remain exactly five ingress rules;
  public HTTP/HTTPS and the two ICMP rules were unchanged. SSH is not open to the Internet.
- Oracle's existing browser session opened successfully. The matching existing deployment
  key was located and SSH authenticated; its contents were never displayed or copied.
- Google login now opens accounts.google.com from the Simulator. User sign-in is pending.
  Telegram still requires a replacement bot token.
- The compromised old Telegram token must not be reused. BotFather revoke/regeneration remains
  a user action; do not put the replacement in chat, logs or source control.
- Photo storage, Anthropic credentials, off-host backups, maps/geocoding, push and email
  delivery remain unconfigured/unimplemented as reported. No paid service has been enabled.

## Verification so far

- Live production health and readiness: HTTP 200 after the full auth deployment.
- Google `POST /v1/auth/google/start`: HTTP 200 with the expected authorization URL.
  Tokens, OAuth state and credential values were not printed.
- Coach live HTTPS probe: JSON 503 with `unavailable`, using a synthetic 30-second signed
  token created and used only on the VM. This did not test an external login provider.
- Backup service returned `Result=success`, `ExecMainStatus=0` before replacing source.
  Prior image is retained as `tafakkur-api:before-coach-20260905`; the two previous source
  files are archived privately at `/opt/tafakkur/coach-before-20260905.tar.gz`.
- A subsequent full backend deployment applied migration 0015 and the session changes.
  The backup service succeeded first. Prior image: `tafakkur-api:before-auth-20260905`;
  private source archive: `/opt/tafakkur/backend-before-auth-20260905.tar.gz`.
  Environment files were excluded from source transfer. Deployment completed successfully.
- `go test ./...` was rerun during Google setup and passed.
- Focused auth and coach tests: passed against local PostgreSQL with fake identity providers.
- Backend `go test ./...`, `go test -race ./...`, `go vet ./...`: passed.
- Gradle/Xcode hook audit: only the documented Kotlin framework build phase found.
- Shared baseline before mobile edits: Android and iOS each 344 tests, 13 failures. Failures
  include the five sleep tests plus balance, two habit tests, Uzbek punctuation, audio,
  activity projection and two journal projection tests. Do not report a clean shared suite.
- After the mobile change: focused network/auth tests passed on Android and iOS; the full
  shared suite ran 346 tests on each platform with the same 13 failures.
- iOS Debug Simulator build passed with the production URL. Installed and launched on
  iPhone 17 Pro / iOS 26.4. Before configuration, Google returned a server error.
  After configuration/deployment, the same mobile button opened the genuine Google sign-in
  page in Safari. User sign-in, profile/actions/refresh/logout UI and all-language UI
  verification remain pending; opening the provider page is not a completed login.
- Production login/profile/actions/refresh/logout and successful iOS provider login: pending.

## Subsequent full backend audit

See [AUDIT_2026-09-05.md](AUDIT_2026-09-05.md). Live synthetic-session profile/refresh/logout
and 57 HTTP checks passed; actual Google login remains unverified. Sleep/Qur’an data-loss
probes reproduced failures, dependencies have known vulnerability findings, and Telegram
needs private-chat and log-redaction fixes before enablement. The backend is not fully ready.
