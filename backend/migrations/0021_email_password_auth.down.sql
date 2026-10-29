DROP INDEX IF EXISTS users_email_provider_unique;
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM users WHERE password_hash IS NOT NULL) THEN
        RAISE EXCEPTION 'email password credentials prevent unsafe rollback';
    END IF;
END $$;
ALTER TABLE users DROP COLUMN IF EXISTS password_hash;
