-- Minimal deletion receipts deliberately survive the users cascade. They contain no
-- contact, provider token, profile, activity, health, journal or finance payload.
CREATE TABLE account_deletions (
    user_id uuid PRIMARY KEY,
    session_id uuid NOT NULL,
    idempotency_key uuid NOT NULL,
    token_proof text NOT NULL CHECK (char_length(token_proof)=64),
    deleted_at timestamptz NOT NULL DEFAULT now(),
    replay_expires_at timestamptz NOT NULL,
    media_pending boolean NOT NULL,
    media_not_before timestamptz NOT NULL,
    apple_revocation_required boolean NOT NULL DEFAULT false
);
CREATE INDEX account_deletions_cleanup ON account_deletions(media_not_before)
    WHERE media_pending;
