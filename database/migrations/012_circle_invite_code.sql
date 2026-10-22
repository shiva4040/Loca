-- Migration 012: Add invite_code to circles table for multi-user discovery and circle sharing
ALTER TABLE circles ADD COLUMN invite_code TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS idx_circles_invite_code ON circles(invite_code);
