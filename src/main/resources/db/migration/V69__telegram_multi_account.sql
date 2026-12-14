-- V42 still guarantees a single owner during reconciliation. Stop legacy writers before cutover.
LOCK TABLE users IN SHARE ROW EXCLUSIVE MODE;
DELETE FROM account_identity_links l
USING users u, auth_identities i
WHERE l.user_id = u.id AND l.identity_id = i.id AND l.channel = 'TELEGRAM'
  AND i.identity_key IS DISTINCT FROM u.telegram_chat_id::text;

UPDATE users u SET auth_channel_required = true
WHERE u.telegram_chat_id IS NULL
  AND NOT u.auth_channel_required
  AND NOT EXISTS (SELECT 1 FROM account_identity_links WHERE user_id = u.id);

INSERT INTO auth_identities(channel, identity_key)
SELECT 'TELEGRAM', telegram_chat_id::text FROM users WHERE telegram_chat_id > 0
ON CONFLICT (channel, identity_key) DO NOTHING;

INSERT INTO account_identity_links(user_id, identity_id, channel, slot)
SELECT u.id, i.id, 'TELEGRAM', 1 FROM users u
JOIN auth_identities i ON i.channel = 'TELEGRAM' AND i.identity_key = u.telegram_chat_id::text
ON CONFLICT (user_id, channel) DO NOTHING;

UPDATE users SET auth_channel_required = false,
    account_number = coalesce(account_number, nextval('auth_account_number_seq'))
WHERE telegram_chat_id > 0 AND (auth_channel_required OR account_number IS NULL);

ALTER TABLE users DROP CONSTRAINT uk_users_telegram_chat_id;
CREATE INDEX IF NOT EXISTS idx_users_telegram_chat ON users(telegram_chat_id) WHERE telegram_chat_id IS NOT NULL;

-- Keep the notification/legacy projection consistent with V67 even for older write paths.
CREATE FUNCTION sync_telegram_identity() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF OLD.telegram_chat_id IS NOT DISTINCT FROM NEW.telegram_chat_id THEN RETURN NEW; END IF;
        IF OLD.telegram_chat_id > 0 THEN
            DELETE FROM account_identity_links WHERE user_id = NEW.id AND channel = 'TELEGRAM';
            UPDATE users SET auth_channel_required = NOT EXISTS (
                SELECT 1 FROM account_identity_links WHERE user_id = NEW.id
            ) WHERE id = NEW.id;
        END IF;
    END IF;
    IF NEW.telegram_chat_id > 0 THEN
        IF link_verified_auth_identity(
            NEW.id, 'TELEGRAM', NEW.telegram_chat_id::text, clock_timestamp() AT TIME ZONE 'UTC'
        ) IS NULL THEN
            RAISE EXCEPTION 'Telegram account limit' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER users_sync_telegram AFTER INSERT OR UPDATE OF telegram_chat_id ON users
FOR EACH ROW EXECUTE FUNCTION sync_telegram_identity();
