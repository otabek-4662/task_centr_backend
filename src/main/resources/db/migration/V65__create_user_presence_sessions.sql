CREATE TABLE user_presence_sessions (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_user_presence_sessions_user ON user_presence_sessions (user_id);
CREATE INDEX idx_user_presence_sessions_expiry ON user_presence_sessions (expires_at);

-- Presence from the previous version has no session records to renew.
UPDATE user_presence SET is_online = FALSE WHERE is_online = TRUE;
