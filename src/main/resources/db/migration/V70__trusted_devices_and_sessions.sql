ALTER TABLE users ADD COLUMN auth_legacy_revoked BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE auth_devices (
    id UUID PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    secret_hash VARCHAR(64) NOT NULL,
    auth_epoch BIGINT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    UNIQUE (user_id, secret_hash),
    UNIQUE (user_id, id)
);

CREATE TABLE auth_sessions (
    id UUID PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_id UUID NOT NULL,
    auth_epoch BIGINT NOT NULL,
    device_name VARCHAR(100) NOT NULL,
    os VARCHAR(40) NOT NULL,
    browser VARCHAR(40) NOT NULL,
    location VARCHAR(80) NOT NULL,
    last_active_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP,
    FOREIGN KEY (user_id, device_id) REFERENCES auth_devices(user_id, id) ON DELETE CASCADE,
    UNIQUE (user_id, id)
);
CREATE INDEX IF NOT EXISTS idx_auth_sessions_device ON auth_sessions(device_id, user_id);
CREATE INDEX IF NOT EXISTS idx_auth_sessions_active ON auth_sessions(user_id, last_active_at DESC)
    WHERE revoked_at IS NULL;
ALTER TABLE refresh_tokens ADD COLUMN session_id UUID,
    ADD FOREIGN KEY (user_id, session_id) REFERENCES auth_sessions(user_id, id) ON DELETE CASCADE;
CREATE INDEX IF NOT EXISTS idx_refresh_session ON refresh_tokens(session_id) WHERE session_id IS NOT NULL;

CREATE TABLE auth_login_flows (
    id UUID PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    auth_epoch BIGINT NOT NULL,
    browser_hash VARCHAR(64) NOT NULL,
    password_auth BOOLEAN NOT NULL,
    telegram_source BIGINT,
    expires_at TIMESTAMP NOT NULL,
    selected_identity BIGINT REFERENCES auth_identities(id)
);
CREATE INDEX IF NOT EXISTS idx_auth_login_flows_user ON auth_login_flows(user_id);
CREATE INDEX IF NOT EXISTS idx_auth_login_flows_identity ON auth_login_flows(selected_identity)
    WHERE selected_identity IS NOT NULL;
-- Resends also need to find consumed and revoked proofs outside the V67 partial index.
CREATE INDEX IF NOT EXISTS idx_auth_challenges_flow ON auth_challenges(flow_id);
CREATE INDEX IF NOT EXISTS idx_auth_login_flows_expiry ON auth_login_flows(expires_at);

ALTER TABLE auth_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_login_flows ENABLE ROW LEVEL SECURITY;
