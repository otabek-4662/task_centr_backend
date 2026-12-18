-- No trustworthy owner exists for pre-migration URLs supplied by clients.
CREATE TABLE chat_uploads (
    file_url varchar(255) PRIMARY KEY,
    thumbnail_url varchar(255) UNIQUE,
    owner_id varchar(255) NOT NULL,
    file_type varchar(100) NOT NULL,
    file_size bigint NOT NULL,
    claimed boolean NOT NULL DEFAULT false
);

CREATE INDEX IF NOT EXISTS idx_active_chat_attachment_url
    ON message_attachments(file_url) WHERE deleted_at IS NULL;

CREATE TABLE telegram_auth_flows (
    id varchar(64) PRIMARY KEY,
    payload text NOT NULL,
    expires_at timestamp NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_telegram_flow_expiry ON telegram_auth_flows(expires_at);
