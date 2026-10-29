-- Immutable command responses are private account data and cascade on deletion.
-- The source row and this ledger/event/progression commit in one transaction.
CREATE TABLE activity_commands (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id uuid NOT NULL,
    feature text NOT NULL,
    semantic_key text NOT NULL,
    fingerprint text NOT NULL,
    source_snapshot jsonb NOT NULL,
    gamification_snapshot jsonb NOT NULL,
    PRIMARY KEY(user_id,event_id),
    UNIQUE(user_id,feature,semantic_key)
);
