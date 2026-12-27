-- Two-clock conflict resolution for rows whose lifecycle status and content are edited
-- independently.
--
-- Whole-object last-write-wins loses a real user action whenever two devices change
-- different parts of one row while one of them is offline: device A completes a task
-- offline at 09:00, device B renames it online at 09:05, A reconnects at 10:00 and its
-- completion is reported stale, so the task is silently "not done" again everywhere.
--
-- 'status_clock' keeps two last-write-wins clocks inside the payload:
--
--   statusChangedAt  orders the lifecycle fields: completedAt, deleted and itself.
--   updatedAt        orders every other field (title, notes, category, due date ...).
--
-- Each side of a conflict wins only the fields its own clock governs, so:
--   * a later rename cannot undo an earlier completion or resurrect a soft deletion;
--   * a stale completion cannot undo a newer "mark not done";
--   * keys unknown to either clock (columns added by a newer client) survive.
-- Rows written before a client carried statusChangedAt fall back to updatedAt, the
-- newest moment their status could have changed. Equal clocks prefer the incoming row,
-- matching the platform's existing `>=` last-write-wins tie rule.

CREATE OR REPLACE FUNCTION sync_clock(j jsonb, key text) RETURNS numeric AS $$
    SELECT CASE
        WHEN jsonb_typeof(j -> key) = 'number' THEN (j ->> key)::numeric
        ELSE NULL
    END
$$ LANGUAGE sql IMMUTABLE;

CREATE OR REPLACE FUNCTION sync_status_clock(a jsonb, b jsonb) RETURNS jsonb AS $$
DECLARE
    base        jsonb := COALESCE(a, '{}'::jsonb);
    incoming    jsonb := COALESCE(b, '{}'::jsonb);
    status_keys text[] := ARRAY['completedAt', 'deleted', 'statusChangedAt'];
    content     jsonb;
    status      jsonb;
    result      jsonb;
BEGIN
    IF COALESCE(sync_clock(incoming, 'updatedAt'), 0) >= COALESCE(sync_clock(base, 'updatedAt'), 0) THEN
        content := incoming;
    ELSE
        content := base;
    END IF;

    IF COALESCE(sync_clock(incoming, 'statusChangedAt'), sync_clock(incoming, 'updatedAt'), 0) >=
       COALESCE(sync_clock(base, 'statusChangedAt'), sync_clock(base, 'updatedAt'), 0) THEN
        status := incoming;
    ELSE
        status := base;
    END IF;

    -- Union first so neither side drops a key the other does not know, then let each
    -- clock's winner overwrite exactly the keys that clock governs.
    result := (base || incoming) || (content - status_keys);
    SELECT result || COALESCE(jsonb_object_agg(key, value), '{}'::jsonb)
      INTO result
      FROM jsonb_each(status)
     WHERE key = ANY (status_keys);
    RETURN result;
END;
$$ LANGUAGE plpgsql IMMUTABLE;

ALTER TABLE sync_policy DROP CONSTRAINT sync_policy_strategy_check;
ALTER TABLE sync_policy ADD CONSTRAINT sync_policy_strategy_check
    CHECK (strategy IN ('lww', 'merge', 'union', 'increment', 'max', 'status_clock'));

-- Productivity tasks: completion and soft deletion are status; everything else is content.
INSERT INTO sync_policy (entity, strategy) VALUES ('task', 'status_clock')
ON CONFLICT (entity) DO UPDATE SET strategy = EXCLUDED.strategy, updated_at = now();
