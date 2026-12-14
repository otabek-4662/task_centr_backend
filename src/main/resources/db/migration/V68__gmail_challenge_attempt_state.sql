-- Serialize failed attempts across all Gmail flows and resends.
ALTER TABLE auth_delivery_state
    ADD COLUMN failed_attempts SMALLINT NOT NULL DEFAULT 0 CHECK (failed_attempts BETWEEN 0 AND 3);
