-- A cancellation fence prevents a delayed original request from erasing data
-- after the client safely recovers from an ambiguous expired-token rejection.
CREATE TABLE account_deletion_cancellations (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    idempotency_key uuid NOT NULL,
    session_id uuid NOT NULL,
    token_proof text NOT NULL CHECK (char_length(token_proof)=64),
    expires_at timestamptz NOT NULL DEFAULT now()+interval '7 days',
    PRIMARY KEY(user_id,idempotency_key)
);
