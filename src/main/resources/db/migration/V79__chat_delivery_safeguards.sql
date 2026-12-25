ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS client_message_id varchar(80);
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS client_payload_hash varchar(64);
-- Include soft-deleted messages so a late retry cannot resurrect a deleted message.
CREATE UNIQUE INDEX IF NOT EXISTS idx_chat_message_sender_client_id ON chat_messages(sender_id,client_message_id) WHERE client_message_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_chat_groups_owner ON chat_groups(owner_id);
CREATE TABLE IF NOT EXISTS chat_moderation_entries (
 id varchar(255) PRIMARY KEY,
 kind varchar(16) NOT NULL CHECK(kind IN ('PUBLIC','GROUP','WORKSPACE')),
 scope_key varchar(255) NOT NULL,
 actor_id varchar(255) NOT NULL,
 action varchar(40) NOT NULL,
 target_id varchar(255) NOT NULL,
 created_at timestamp NOT NULL,
 target_at timestamp NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_chat_moderation_scope ON chat_moderation_entries(kind,scope_key,created_at DESC,id);
CREATE INDEX IF NOT EXISTS idx_chat_moderation_platform ON chat_moderation_entries(kind,created_at DESC,id);
