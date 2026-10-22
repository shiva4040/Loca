-- Migration 002: Locations & Location History (Phases 7 & 9)
-- WAL mode, Foreign keys, and Busy Timeout are configured at connection time.

-- 7. Locations Table (latest known location per user per circle)
CREATE TABLE IF NOT EXISTS locations (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  latitude REAL NOT NULL CHECK(latitude >= -90.0 AND latitude <= 90.0),
  longitude REAL NOT NULL CHECK(longitude >= -180.0 AND longitude <= 180.0),
  accuracy REAL CHECK(accuracy IS NULL OR accuracy >= 0),
  timestamp TEXT NOT NULL,
  speed REAL CHECK(speed IS NULL OR speed >= 0),
  bearing REAL CHECK(bearing IS NULL OR (bearing >= 0 AND bearing <= 360)),
  altitude REAL,
  battery INTEGER CHECK(battery IS NULL OR (battery >= 0 AND battery <= 100)),
  motion_state TEXT DEFAULT 'STATIONARY',
  online_state TEXT DEFAULT 'LIVE',
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  UNIQUE(user_id, circle_id)
);

-- 8. Location History Table (historical GPS points)
CREATE TABLE IF NOT EXISTS location_history (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  latitude REAL NOT NULL CHECK(latitude >= -90.0 AND latitude <= 90.0),
  longitude REAL NOT NULL CHECK(longitude >= -180.0 AND longitude <= 180.0),
  accuracy REAL CHECK(accuracy IS NULL OR accuracy >= 0),
  timestamp TEXT NOT NULL,
  speed REAL CHECK(speed IS NULL OR speed >= 0),
  bearing REAL CHECK(bearing IS NULL OR (bearing >= 0 AND bearing <= 360)),
  altitude REAL,
  battery INTEGER CHECK(battery IS NULL OR (battery >= 0 AND battery <= 100)),
  motion_state TEXT DEFAULT 'STATIONARY',
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

-- Indexes for location lookup & history filtering
CREATE INDEX IF NOT EXISTS idx_locations_circle_id ON locations(circle_id);
CREATE INDEX IF NOT EXISTS idx_locations_user_id ON locations(user_id);
CREATE INDEX IF NOT EXISTS idx_locations_circle_user ON locations(circle_id, user_id);

CREATE INDEX IF NOT EXISTS idx_location_history_circle_user_time ON location_history(circle_id, user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_location_history_user_time ON location_history(user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_location_history_timestamp ON location_history(timestamp);
