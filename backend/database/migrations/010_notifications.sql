-- Migration 010: Persistent Notifications (Phase 19)
-- Stores persistent notifications per authorized Circle user.

CREATE TABLE IF NOT EXISTS notifications (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  type TEXT NOT NULL CHECK (type IN ('EMERGENCY_ALERT', 'ACCIDENT_DETECTED', 'EMERGENCY_RESOLVED', 'PLACE_ALERT', 'TRIP_UPDATE', 'DRIVING_EVENT')),
  title TEXT NOT NULL,
  body TEXT NOT NULL,
  entity_type TEXT,
  entity_id TEXT,
  is_read INTEGER NOT NULL DEFAULT 0 CHECK (is_read IN (0, 1)),
  read_at TEXT,
  delivery_status TEXT DEFAULT 'DELIVERED',
  metadata TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_read ON notifications(user_id, is_read, created_at);
CREATE INDEX IF NOT EXISTS idx_notifications_circle ON notifications(circle_id, created_at);
CREATE INDEX IF NOT EXISTS idx_notifications_dedup ON notifications(user_id, entity_id, type);
