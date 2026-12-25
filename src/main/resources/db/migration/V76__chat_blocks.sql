CREATE TABLE IF NOT EXISTS chat_blocks (
 id varchar(255) PRIMARY KEY,
 blocker_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 blocked_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at timestamp NOT NULL,
 UNIQUE(blocker_id,blocked_id),
 CHECK(blocker_id<>blocked_id)
);
CREATE INDEX IF NOT EXISTS idx_chat_blocks_reverse ON chat_blocks(blocked_id,blocker_id);
ALTER TABLE chat_group_members ADD COLUMN IF NOT EXISTS invited_by_id varchar(255);
