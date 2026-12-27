DROP TABLE IF EXISTS thought_comments;

-- Repost rows have empty text and would render as blank posts without the column
-- that explains them, so they cannot survive the rollback.
DELETE FROM thoughts WHERE repost_of_id IS NOT NULL;
DROP INDEX IF EXISTS thoughts_repost_unique;
ALTER TABLE thoughts
    DROP CONSTRAINT IF EXISTS thoughts_repost_shape,
    DROP COLUMN IF EXISTS repost_of_id;
