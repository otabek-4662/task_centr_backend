-- The original challenge stays consumed after verification. Completion is a
-- separate one-time transition shared by both choices for the same mailbox.
ALTER TABLE auth_challenges
    ADD COLUMN browser_hash VARCHAR(64),
    ADD COLUMN account_context BYTEA,
    ADD COLUMN completed_at TIMESTAMP(6),
    ADD CONSTRAINT ck_auth_challenge_completion CHECK (
        completed_at IS NULL OR (consumed_at IS NOT NULL AND completed_at >= consumed_at)
    );

CREATE INDEX IF NOT EXISTS idx_password_reset_tokens_unused_user
    ON password_reset_tokens(user_id) WHERE NOT used;
