-- Comments and reposts for the thoughts feed.
--
-- A repost is a thought row that points at its original and carries no text of
-- its own, so the newest-first feed keeps one keyset over one table. Every
-- interaction (like, comment, repost) targets the original, never a repost row.
--
-- Comment and repost counts are derived from these rows on read instead of being
-- denormalized: deleting an account cascades its comments and reposts away, and a
-- derived count can never drift the way an unadjusted counter would.

ALTER TABLE thoughts
    ADD COLUMN repost_of_id uuid REFERENCES thoughts(id) ON DELETE CASCADE,
    ADD CONSTRAINT thoughts_repost_shape
        CHECK (repost_of_id IS NULL OR (text = '' AND repost_of_id <> id));

-- One repost per user per original. Also serves repost counts and reposted_by_me.
CREATE UNIQUE INDEX thoughts_repost_unique
    ON thoughts (repost_of_id, user_id)
    WHERE repost_of_id IS NOT NULL;

CREATE TABLE thought_comments (
    -- Chosen by the client per composed comment, so a retried request is a replay.
    id         uuid PRIMARY KEY,
    thought_id uuid NOT NULL REFERENCES thoughts(id) ON DELETE CASCADE,
    user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    text       text NOT NULL CHECK (char_length(text) BETWEEN 1 AND 300),
    created_at timestamptz NOT NULL DEFAULT now()
);

-- Oldest-first keyset pagination of one thread, and per-thought comment counts.
CREATE INDEX thought_comments_thread
    ON thought_comments (thought_id, created_at, id);
