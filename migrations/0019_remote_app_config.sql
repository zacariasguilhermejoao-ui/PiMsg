CREATE TABLE IF NOT EXISTS app_remote_config (
  config_key TEXT PRIMARY KEY,
  revision INTEGER NOT NULL DEFAULT 1,
  config_json TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO app_remote_config (config_key, revision, config_json, updated_at)
VALUES (
  'public',
  1,
  '{"app":{"package_name":"com.pimsg.isabstudio","minimum_version_code":4,"latest_version_code":4,"latest_version_name":"1.0.2"},"features":{"remote_config":true,"announcements":true,"maintenance_mode":false},"presentation":{"announcement":null,"theme":"system"}}',
  CAST(strftime('%s','now') AS INTEGER) * 1000
);
