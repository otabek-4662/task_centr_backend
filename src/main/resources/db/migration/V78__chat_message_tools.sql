CREATE TABLE IF NOT EXISTS chat_hidden_messages (
 id varchar(255) PRIMARY KEY,user_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 message_id varchar(255) NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE,UNIQUE(user_id,message_id)
);
CREATE TABLE IF NOT EXISTS chat_pinned_messages (
 id varchar(255) PRIMARY KEY,kind varchar(16) NOT NULL CHECK(kind IN ('PUBLIC','DIRECT','GROUP','WORKSPACE')),
 scope_key varchar(255) NOT NULL,message_id varchar(255) NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE,
 pinned_by varchar(255) NOT NULL,UNIQUE(kind,scope_key)
);
CREATE TABLE IF NOT EXISTS chat_reports (
 id varchar(255) PRIMARY KEY,kind varchar(16) NOT NULL CHECK(kind IN ('PUBLIC','DIRECT','GROUP','WORKSPACE')),
 scope_key varchar(255) NOT NULL,message_id varchar(255) NOT NULL,reporter_id varchar(255) NOT NULL,
 author_id varchar(255) NOT NULL,evidence varchar(2000) NOT NULL,reason varchar(500) NOT NULL,
 message_created_at timestamp NOT NULL,created_at timestamp NOT NULL,
 status varchar(16) NOT NULL CHECK(status IN ('OPEN','DISMISSED','RESOLVED','DELETED')),
 resolved_by varchar(255),resolved_at timestamp,resolution varchar(500),UNIQUE(reporter_id,message_id)
);
CREATE INDEX IF NOT EXISTS idx_chat_reports_scope ON chat_reports(kind,scope_key,created_at DESC,id);
