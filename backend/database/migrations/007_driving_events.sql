-- Migration 007: Driving Events (Phase 14)
-- Heuristic driving safety observations detected from movement and telemetry.

CREATE TABLE IF NOT EXISTS driving_events (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  trip_id TEXT,
  timestamp TEXT NOT NULL,
  event_type TEXT NOT NULL CHECK (event_type IN ('HARSH_ACCELERATION', 'HARSH_BRAKING', 'SPEEDING', 'SHARP_TURN')),
  severity TEXT NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
  latitude REAL,
  longitude REAL,
  speed REAL,
  value REAL,
  threshold REAL,
  metadata TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_driving_events_user_circle ON driving_events(user_id, circle_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_driving_events_trip_id ON driving_events(trip_id);
CREATE INDEX IF NOT EXISTS idx_driving_events_type ON driving_events(event_type);
