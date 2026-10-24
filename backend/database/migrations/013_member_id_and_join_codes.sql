-- Migration 013: Add unique public member_id to users, secure circle_join_codes, and circle_join_requests

-- 1. Add unique non-sequential member_id to users
ALTER TABLE users ADD COLUMN member_id TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_member_id ON users(member_id);

-- 2. Secure Circle Join Codes with hashing, expiration, usage limits, and revocation
CREATE TABLE IF NOT EXISTS circle_join_codes (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  creator_id TEXT NOT NULL,
  code TEXT NOT NULL,
  code_hash TEXT NOT NULL UNIQUE,
  max_uses INTEGER DEFAULT NULL,
  uses_count INTEGER NOT NULL DEFAULT 0,
  expires_at TEXT,
  is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  revoked_at TEXT,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (creator_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_circle_join_codes_hash ON circle_join_codes(code_hash);
CREATE INDEX IF NOT EXISTS idx_circle_join_codes_circle_id ON circle_join_codes(circle_id);

-- 3. Circle Join Requests for approval/rejection workflow
CREATE TABLE IF NOT EXISTS circle_join_requests (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  join_code_id TEXT,
  status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  reviewed_at TEXT,
  reviewed_by TEXT,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL,
  FOREIGN KEY (join_code_id) REFERENCES circle_join_codes(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_circle_join_requests_circle ON circle_join_requests(circle_id);
CREATE INDEX IF NOT EXISTS idx_circle_join_requests_user ON circle_join_requests(user_id);
