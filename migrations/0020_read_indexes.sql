-- Indices para reduzir as linhas lidas no D1 (limpeza de ficheiros e mensagens temporarias).
CREATE INDEX IF NOT EXISTS idx_media_created ON media(created_at);
CREATE INDEX IF NOT EXISTS idx_messages_media ON messages(media_id);
CREATE INDEX IF NOT EXISTS idx_messages_reply_to ON messages(reply_to_id);
CREATE INDEX IF NOT EXISTS idx_messages_expiry ON messages(conversation_id, expires_at) WHERE expires_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_stories_media ON stories(media_id);
CREATE INDEX IF NOT EXISTS idx_users_avatar_key ON users(avatar_key);
CREATE INDEX IF NOT EXISTS idx_users_intro_video_key ON users(intro_video_key);
CREATE INDEX IF NOT EXISTS idx_users_cover_key ON users(profile_cover_key);
CREATE INDEX IF NOT EXISTS idx_contact_links_image ON contact_links(image_media_id);
