-- Migration 006: Telemetry Records (Phase 13)
-- Ingests raw and processed sensor measurements from device telemetry.

CREATE TABLE IF NOT EXISTS telemetry_records (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  timestamp TEXT NOT NULL,
  latitude REAL,
  longitude REAL,
  speed REAL,
  bearing REAL,
  accuracy REAL,
  altitude REAL,
  accelerometer_x REAL,
  accelerometer_y REAL,
  accelerometer_z REAL,
  gyroscope_x REAL,
  gyroscope_y REAL,
  gyroscope_z REAL,
  battery INTEGER CHECK (battery IS NULL OR (battery >= 0 AND battery <= 100)),
  motion_state TEXT,
  screen_state TEXT,
  device_orientation TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_telemetry_user_circle_time ON telemetry_records(user_id, circle_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_telemetry_timestamp ON telemetry_records(timestamp);
