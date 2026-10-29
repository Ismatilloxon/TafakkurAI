-- Local email/password identities keep a bcrypt password hash beside the
-- provider identity. Existing Google/Apple/Telegram/phone rows stay nullable.
ALTER TABLE users ADD COLUMN password_hash text;

-- One local account owns an email address, case-insensitively. Other provider
-- identities may retain the same contact email because they are separate,
-- externally verified identities and are not silently merged.
CREATE UNIQUE INDEX users_email_provider_unique
    ON users (lower(email))
    WHERE provider = 'email' AND email IS NOT NULL;
