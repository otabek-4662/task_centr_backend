-- Expand the auth schema while the existing email and Telegram readers still use users.
ALTER TABLE users
    ALTER COLUMN password DROP NOT NULL,
    ADD COLUMN account_number BIGINT UNIQUE CHECK (account_number > 0),
    ADD COLUMN auth_trial_expires_at TIMESTAMP(6),
    ADD COLUMN auth_channel_required BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN auth_credentials_configured BOOLEAN,
    ADD COLUMN auth_two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_users_auth_trial_duration CHECK (
        auth_trial_expires_at = created_at + INTERVAL '24 hours'
    ),
    ADD CONSTRAINT ck_users_auth_credentials CHECK (
        auth_credentials_configured IS DISTINCT FROM TRUE OR password IS NOT NULL
    );

CREATE SEQUENCE auth_account_number_seq AS BIGINT OWNED BY users.account_number;

CREATE FUNCTION auth_identity_key(p_channel TEXT, p_identifier TEXT)
RETURNS TEXT
LANGUAGE SQL IMMUTABLE STRICT
AS $$
    SELECT CASE
        WHEN p_channel = 'GMAIL' AND lower(btrim(p_identifier) COLLATE "C")
            ~ '^[a-z0-9.]+([+][^@[:space:]]+)?@gmail[.]com$'
        THEN NULLIF(replace(split_part(split_part(lower(btrim(p_identifier) COLLATE "C"), '@', 1),
                                       '+', 1), '.', ''), '') || '@gmail.com'
        WHEN p_channel = 'TELEGRAM' AND p_identifier ~ '^[1-9][0-9]*$'
        THEN p_identifier
    END
$$;

CREATE TABLE auth_identities (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    channel VARCHAR(8) NOT NULL CHECK (channel IN ('GMAIL', 'TELEGRAM')),
    identity_key VARCHAR(255) NOT NULL,
    telegram_display_name VARCHAR(255),
    telegram_username VARCHAR(255),
    telegram_photo_url TEXT,
    CONSTRAINT ck_auth_identity_canonical CHECK (
        auth_identity_key(channel, identity_key) IS NOT NULL
        AND auth_identity_key(channel, identity_key) = identity_key
    ),
    CONSTRAINT ck_auth_identity_profile CHECK (
        channel = 'TELEGRAM' OR (telegram_display_name IS NULL
            AND telegram_username IS NULL AND telegram_photo_url IS NULL)
    ),
    UNIQUE (channel, identity_key),
    UNIQUE (id, channel)
);

CREATE TABLE account_identity_links (
    user_id VARCHAR(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    identity_id BIGINT NOT NULL,
    channel VARCHAR(8) NOT NULL,
    slot SMALLINT NOT NULL,
    -- Historical Telegram verification time was not recorded.
    verified_at TIMESTAMP(6),
    PRIMARY KEY (user_id, channel),
    CONSTRAINT fk_account_identity_channel FOREIGN KEY (identity_id, channel)
        REFERENCES auth_identities(id, channel),
    CONSTRAINT ck_account_identity_slot CHECK (
        (channel = 'GMAIL' AND slot BETWEEN 1 AND 2)
        OR (channel = 'TELEGRAM' AND slot BETWEEN 1 AND 3)
    ),
    CONSTRAINT ck_account_identity_verification CHECK (channel = 'TELEGRAM' OR verified_at IS NOT NULL),
    UNIQUE (identity_id, slot)
);

CREATE TABLE auth_challenges (
    id UUID PRIMARY KEY,
    flow_id UUID NOT NULL,
    identity_id BIGINT NOT NULL,
    channel VARCHAR(8) NOT NULL,
    user_id VARCHAR(255) REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(32) NOT NULL CHECK (purpose IN (
        'REGISTER', 'LINK', 'LOGIN', 'RESET_PASSWORD', 'CHANGE_GMAIL', 'SET_PASSWORD', 'VERIFY_DEVICE'
    )),
    method VARCHAR(8) NOT NULL CHECK (method = 'CODE' OR (method = 'LINK' AND channel = 'GMAIL')),
    proof_hash BYTEA NOT NULL CHECK (octet_length(proof_hash) = 32),
    created_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL CHECK (expires_at > created_at),
    sent_at TIMESTAMP(6) CHECK (sent_at >= created_at),
    consumed_at TIMESTAMP(6) CHECK (consumed_at >= created_at AND consumed_at < expires_at),
    revoked_at TIMESTAMP(6) CHECK (revoked_at >= created_at),
    failed_attempts SMALLINT NOT NULL DEFAULT 0 CHECK (failed_attempts BETWEEN 0 AND 3),
    FOREIGN KEY (identity_id, channel) REFERENCES auth_identities(id, channel),
    CHECK (consumed_at IS NULL OR revoked_at IS NULL)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_auth_challenges_open_flow ON auth_challenges(flow_id)
    WHERE consumed_at IS NULL AND revoked_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_auth_challenges_identity_sent ON auth_challenges(identity_id, sent_at)
    WHERE sent_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_auth_challenges_user ON auth_challenges(user_id) WHERE user_id IS NOT NULL;

CREATE TABLE auth_delivery_state (
    identity_id BIGINT PRIMARY KEY REFERENCES auth_identities(id) ON DELETE CASCADE,
    blocked_until TIMESTAMP(6)
);

ALTER TABLE auth_identities ENABLE ROW LEVEL SECURITY;
ALTER TABLE account_identity_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_delivery_state ENABLE ROW LEVEL SECURITY;

-- Include historical soft deletes in numbering. Keep their links reserved until cleanup.
WITH numbered AS (
    SELECT id, row_number() OVER (ORDER BY created_at, id) AS assigned_number
    FROM users
)
UPDATE users u
SET account_number = numbered.assigned_number,
    auth_channel_required = coalesce(u.telegram_chat_id <= 0, TRUE),
    auth_credentials_configured = CASE
        WHEN u.email ~ '^tg_[0-9]+@taskcenter[.]local$' THEN NULL
        ELSE TRUE
    END
FROM numbered
WHERE numbered.id = u.id;

SELECT setval('auth_account_number_seq', coalesce(max(account_number), 1), count(*) > 0)
FROM users;

-- A private Telegram chat ID is a user ID. Group IDs stay in the legacy column only.
INSERT INTO auth_identities(channel, identity_key)
SELECT 'TELEGRAM', telegram_chat_id::TEXT
FROM users
WHERE telegram_chat_id > 0;

INSERT INTO account_identity_links(user_id, identity_id, channel, slot)
SELECT u.id, i.id, i.channel, 1
FROM users u
JOIN auth_identities i ON i.channel = 'TELEGRAM' AND i.identity_key = u.telegram_chat_id::TEXT;

-- Call after verifying the proof, inside the transaction that consumes it.
-- Returns the existing/new slot or NULL if the identity is full.
CREATE FUNCTION link_verified_auth_identity(p_user_id VARCHAR, p_channel VARCHAR, p_identifier TEXT,
                                            p_verified_at TIMESTAMP)
RETURNS SMALLINT
LANGUAGE plpgsql
AS $$
DECLARE
    v_key TEXT := auth_identity_key(p_channel, p_identifier);
    v_identity_id BIGINT;
    v_slot SMALLINT;
BEGIN
    IF v_key IS NULL OR p_verified_at IS NULL THEN
        RAISE EXCEPTION 'Invalid identity or missing verification time' USING ERRCODE = '22023';
    END IF;

    PERFORM 1 FROM users WHERE id = p_user_id AND deleted_at IS NULL AND NOT blocked FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Account is unavailable' USING ERRCODE = '22023';
    END IF;

    INSERT INTO auth_identities(channel, identity_key) VALUES (p_channel, v_key)
    ON CONFLICT (channel, identity_key) DO NOTHING;

    SELECT id INTO STRICT v_identity_id
    FROM auth_identities
    WHERE channel = p_channel AND identity_key = v_key
    FOR UPDATE;

    SELECT slot INTO v_slot FROM account_identity_links
    WHERE user_id = p_user_id AND identity_id = v_identity_id;
    IF FOUND THEN
        RETURN v_slot;
    END IF;

    SELECT candidate INTO v_slot
    FROM generate_series(1, CASE WHEN p_channel = 'GMAIL' THEN 2 ELSE 3 END) AS candidate
    WHERE NOT EXISTS (
        SELECT 1 FROM account_identity_links WHERE identity_id = v_identity_id AND slot = candidate
    )
    ORDER BY candidate
    LIMIT 1;

    IF v_slot IS NULL THEN
        RETURN NULL;
    END IF;

    INSERT INTO account_identity_links(user_id, identity_id, channel, slot, verified_at)
    VALUES (p_user_id, v_identity_id, p_channel, v_slot, p_verified_at);

    UPDATE users
    SET account_number = coalesce(account_number, nextval('auth_account_number_seq')),
        auth_channel_required = FALSE
    WHERE id = p_user_id;

    RETURN v_slot;
END;
$$;
