-- Additive group lifecycle; workspace chat membership remains authoritative in workspace_members.
CREATE TABLE IF NOT EXISTS chat_groups (
 id varchar(255) PRIMARY KEY,
 owner_id varchar(255) NOT NULL REFERENCES users(id),
 title varchar(80) NOT NULL,
 description varchar(500) NOT NULL,
 public_group boolean NOT NULL,
 approval_required boolean NOT NULL,
 full_history boolean NOT NULL,
 member_write boolean NOT NULL,
 member_files boolean NOT NULL,
 member_reactions boolean NOT NULL,
 member_invite boolean NOT NULL,
 member_pin boolean NOT NULL,
 created_at timestamp NOT NULL
);
CREATE TABLE IF NOT EXISTS chat_group_members (
 id varchar(255) PRIMARY KEY,
 group_id varchar(255) NOT NULL REFERENCES chat_groups(id) ON DELETE CASCADE,
 user_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 role varchar(16) NOT NULL CHECK(role IN ('OWNER','ADMIN','MEMBER')),
 state varchar(16) NOT NULL CHECK(state IN ('INVITED','REQUESTED','ACTIVE','REMOVED','LEFT')),
 rights integer NOT NULL CHECK(rights BETWEEN 0 AND 31),
 joined_at timestamp,
 UNIQUE(group_id,user_id),
 CHECK(state <> 'ACTIVE' OR joined_at IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS idx_chat_groups_public ON chat_groups(created_at DESC,id) WHERE public_group;
CREATE INDEX IF NOT EXISTS idx_chat_group_members_user ON chat_group_members(user_id,state,group_id);
CREATE INDEX IF NOT EXISTS idx_chat_group_members_group ON chat_group_members(group_id,state,id);
