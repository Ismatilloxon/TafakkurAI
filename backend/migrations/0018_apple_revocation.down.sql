DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM account_deletions WHERE apple_token_ciphertext IS NOT NULL) THEN
        RAISE EXCEPTION 'outstanding Apple revocation prevents rollback';
    END IF;
END $$;
ALTER TABLE account_deletions DROP COLUMN apple_token_ciphertext;
ALTER TABLE account_deletions DROP COLUMN apple_not_before;
DROP TABLE apple_credentials;
