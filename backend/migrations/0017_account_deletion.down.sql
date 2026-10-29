-- Never discard outstanding deletion jobs during a rollback.
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM account_deletions WHERE media_pending OR apple_revocation_required) THEN
        RAISE EXCEPTION 'outstanding account deletion cleanup prevents rollback';
    END IF;
END $$;
DROP TABLE account_deletions;
