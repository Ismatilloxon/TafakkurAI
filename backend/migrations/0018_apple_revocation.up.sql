-- Apple refresh tokens are authenticated encrypted using an independent runtime
-- key. Source credentials cascade; a copied ciphertext outbox survives deletion.
CREATE TABLE apple_credentials (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    token_ciphertext bytea NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE account_deletions ADD COLUMN apple_token_ciphertext bytea;
ALTER TABLE account_deletions ADD COLUMN apple_not_before timestamptz NOT NULL DEFAULT now();
