CREATE TABLE IF NOT EXISTS chat_room_states (
 id varchar(255) PRIMARY KEY,
 user_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 kind varchar(16) NOT NULL CHECK(kind IN ('PUBLIC','DIRECT','GROUP','WORKSPACE')),
 scope_key varchar(255) NOT NULL,
 pinned boolean NOT NULL,
 archived boolean NOT NULL,
 notification_mode varchar(16) NOT NULL CHECK(notification_mode IN ('ALL','MENTIONS','MUTED')),
 last_read_id varchar(255),
 last_read_at timestamp,
 UNIQUE(user_id,kind,scope_key),
 CHECK((last_read_id IS NULL)=(last_read_at IS NULL))
);
CREATE INDEX IF NOT EXISTS idx_chat_room_states_readers ON chat_room_states(kind,scope_key,last_read_at,last_read_id);
