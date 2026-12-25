-- Extend the existing message store, preserve legacy PUBLIC and DIRECT rows.
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS room_id varchar(255);
ALTER TABLE chat_messages ADD CONSTRAINT ck_chat_message_room_scope
 CHECK ((type IN ('PUBLIC','DIRECT') AND room_id IS NULL)
     OR (type IN ('GROUP','WORKSPACE') AND room_id IS NOT NULL AND recipient_id IS NULL));
CREATE INDEX IF NOT EXISTS idx_chat_messages_room_history ON chat_messages(type,room_id,created_at DESC,id DESC)
 WHERE deleted_at IS NULL AND room_id IS NOT NULL;
