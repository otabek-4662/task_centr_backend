CREATE TABLE IF NOT EXISTS telegram_android_attempts (
    id UUID PRIMARY KEY,
    challenge VARCHAR(43) NOT NULL,
    state_proof VARCHAR(43),
    status VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'VERIFIED', 'FAILED', 'CANCELED', 'CONSUMED')),
    payload TEXT,
    expires_at TIMESTAMP NOT NULL,
    CHECK ((status = 'VERIFIED') = (payload IS NOT NULL)),
    CHECK (status = 'PENDING' OR state_proof IS NULL)
);

CREATE INDEX IF NOT EXISTS idx_telegram_android_attempts_expiry ON telegram_android_attempts (expires_at);
