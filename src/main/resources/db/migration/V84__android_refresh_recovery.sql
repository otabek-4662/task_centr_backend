ALTER TABLE refresh_tokens ADD COLUMN IF NOT EXISTS recovery_key_hash VARCHAR(64);
