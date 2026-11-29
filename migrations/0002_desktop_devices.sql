-- Desktop pairing and revocable PiMsg browser sessions
CREATE TABLE IF NOT EXISTS desktop_pairings (
  id TEXT PRIMARY KEY,
  token_hash TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  approved_at INTEGER,
  claimed_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_desktop_pairings_expiry ON desktop_pairings(expires_at);
CREATE TABLE IF NOT EXISTS desktop_sessions (
  id TEXT PRIMARY KEY,
  pair_id TEXT NOT NULL UNIQUE REFERENCES desktop_pairings(id) ON DELETE CASCADE,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL UNIQUE,
  device_name TEXT NOT NULL DEFAULT 'Computador',
  created_at INTEGER NOT NULL,
  last_seen_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  revoked_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_desktop_sessions_user ON desktop_sessions(user_id, revoked_at, last_seen_at);
