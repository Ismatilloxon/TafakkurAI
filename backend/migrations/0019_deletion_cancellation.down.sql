DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM account_deletion_cancellations WHERE expires_at>now()) THEN
        RAISE EXCEPTION 'live account deletion cancellation fences prevent rollback';
    END IF;
END $$;
DROP TABLE account_deletion_cancellations;
