CREATE TABLE IF NOT EXISTS user_profiles (
  user_id varchar(255) PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  bio varchar(160), profession varchar(60), city varchar(60), links varchar(2048),
  status_emoji varchar(32), status_text varchar(80), status_busy boolean NOT NULL DEFAULT false,
  status_expires_at timestamp, status_audience varchar(16)
);
CREATE TABLE IF NOT EXISTS profile_visibility (
  user_id varchar(255) NOT NULL REFERENCES user_profiles(user_id) ON DELETE CASCADE,
  field_name varchar(40) NOT NULL,
  audience varchar(16) NOT NULL CHECK(audience IN ('ALL','CONTACTS','WORKSPACE','SELF')),
  PRIMARY KEY(user_id,field_name)
);
CREATE TABLE IF NOT EXISTS profile_follows (
  id varchar(255) PRIMARY KEY,
  follower_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  followed_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  UNIQUE(follower_id,followed_id), CHECK(follower_id<>followed_id)
);
CREATE INDEX IF NOT EXISTS idx_profile_follows_reverse ON profile_follows(followed_id,follower_id);
CREATE TABLE IF NOT EXISTS profile_friendships (
  id varchar(255) PRIMARY KEY,
  low_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  high_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  requester_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  state varchar(16) NOT NULL CHECK(state IN ('PENDING','ACCEPTED','DECLINED','CANCELLED','REMOVED')),
  updated_at timestamp NOT NULL,
  UNIQUE(low_id,high_id), CHECK(low_id<>high_id),
  CHECK(requester_id=low_id OR requester_id=high_id)
);
CREATE INDEX IF NOT EXISTS idx_profile_friends_reverse ON profile_friendships(high_id,low_id);
