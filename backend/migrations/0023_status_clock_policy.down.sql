-- Returns tasks to the platform default (whole-row last-write-wins). Stored payloads
-- are unchanged: both clocks remain ordinary keys that older code ignores.
DELETE FROM sync_policy WHERE entity = 'task' AND strategy = 'status_clock';
UPDATE sync_policy SET strategy = 'lww', updated_at = now() WHERE strategy = 'status_clock';

ALTER TABLE sync_policy DROP CONSTRAINT sync_policy_strategy_check;
ALTER TABLE sync_policy ADD CONSTRAINT sync_policy_strategy_check
    CHECK (strategy IN ('lww', 'merge', 'union', 'increment', 'max'));

DROP FUNCTION IF EXISTS sync_status_clock(jsonb, jsonb);
DROP FUNCTION IF EXISTS sync_clock(jsonb, text);
