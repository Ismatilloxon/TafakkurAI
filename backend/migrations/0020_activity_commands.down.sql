-- Immutable command identities must not be discarded and then awarded again.
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM activity_commands) THEN
        RAISE EXCEPTION 'activity command history prevents unsafe rollback';
    END IF;
END $$;
DROP TABLE activity_commands;
