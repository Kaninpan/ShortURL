ALTER TABLE users
    ADD COLUMN auth_version INTEGER NOT NULL DEFAULT 0;

ALTER TABLE email_verification_tokens
    ADD COLUMN target_email VARCHAR(255),
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE password_reset_tokens
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS idx_email_verification_token_hash
    ON email_verification_tokens(token_hash);

CREATE INDEX IF NOT EXISTS idx_password_reset_token_hash
    ON password_reset_tokens(token_hash);
