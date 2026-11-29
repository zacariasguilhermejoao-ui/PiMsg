-- Separate QR approval secret, browser polling secret and final desktop session token.
ALTER TABLE desktop_pairings ADD COLUMN poll_token_hash TEXT;
ALTER TABLE desktop_pairings ADD COLUMN session_token_once TEXT;
