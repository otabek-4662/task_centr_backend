-- Keep foreign keys to shared history, but never allow an anonymized row to log in again.
ALTER TABLE users ADD COLUMN finalized_at TIMESTAMP(6),
    ADD CONSTRAINT ck_users_finalized CHECK (finalized_at IS NULL OR (
        deleted_at IS NOT NULL AND finalized_at >= deleted_at + INTERVAL '7 days'
        AND blocked AND password IS NULL AND telegram_chat_id IS NULL AND calendar_token IS NULL
        AND telegram_link_token IS NULL AND account_number IS NULL));
CREATE INDEX IF NOT EXISTS idx_users_retirement ON users(deleted_at, id)
    WHERE deleted_at IS NOT NULL AND finalized_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_terminal_verification_recipient ON email_jobs(to_email)
    WHERE template_name='email/gmail_verification' AND status IN ('SENT','FAILED');

ALTER TABLE workspaces ADD COLUMN restore_owner_id VARCHAR(255) REFERENCES users(id);
CREATE INDEX IF NOT EXISTS idx_workspaces_restore_owner ON workspaces(restore_owner_id)
    WHERE restore_owner_id IS NOT NULL;

-- Serialize even a workspace insert started before its owner's deletion.
-- A later ownership change invalidates the previous handoff, even if the same owner returns.
CREATE FUNCTION check_workspace_handoff() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.owner_id IS DISTINCT FROM OLD.owner_id
        AND NEW.restore_owner_id IS NOT DISTINCT FROM OLD.restore_owner_id THEN
        NEW.restore_owner_id := NULL;
    END IF;
    IF NEW.deleted_at IS NULL AND (TG_OP = 'INSERT' OR NEW.owner_id IS DISTINCT FROM OLD.owner_id
        OR OLD.deleted_at IS NOT NULL) THEN
        PERFORM 1 FROM users WHERE id = NEW.owner_id AND deleted_at IS NULL FOR SHARE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'Workspace owner unavailable' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS workspace_handoff ON workspaces;
CREATE TRIGGER workspace_handoff BEFORE INSERT OR UPDATE OF owner_id, deleted_at ON workspaces
    FOR EACH ROW EXECUTE FUNCTION check_workspace_handoff();

-- Retain per-address quota history. An outstanding account-bound proof must never revive.
CREATE FUNCTION cancel_account_proofs() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.deleted_at IS DISTINCT FROM OLD.deleted_at OR (NEW.blocked AND NOT OLD.blocked) THEN
        DELETE FROM auth_login_flows WHERE user_id = NEW.id;
        UPDATE auth_challenges SET revoked_at = greatest(created_at, clock_timestamp() AT TIME ZONE 'UTC')
            WHERE user_id = NEW.id AND consumed_at IS NULL AND revoked_at IS NULL;
    END IF;
    RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS cancel_disabled_account_proofs ON users;
CREATE TRIGGER cancel_disabled_account_proofs AFTER UPDATE OF blocked, deleted_at ON users
    FOR EACH ROW EXECUTE FUNCTION cancel_account_proofs();
