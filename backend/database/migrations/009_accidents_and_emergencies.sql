-- Migration 009: Accidents and Emergency Events (Phases 16, 17, 18)
-- Supports heuristic accident detection lifecycle and manual SOS emergencies.

CREATE TABLE IF NOT EXISTS accident_events (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  trip_id TEXT,
  detected_at TEXT NOT NULL,
  latitude REAL,
  longitude REAL,
  speed REAL,
  confidence REAL NOT NULL CHECK (confidence >= 0.0 AND confidence <= 1.0),
  detection_type TEXT NOT NULL,
  sensor_summary TEXT,
  status TEXT NOT NULL CHECK (status IN ('DETECTED', 'COUNTDOWN', 'CANCELLED', 'ACTIVE', 'ACKNOWLEDGED', 'RESOLVED', 'FAILED')),
  countdown_started_at TEXT,
  activated_at TEXT,
  cancelled_at TEXT,
  resolved_at TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_accident_events_user_circle ON accident_events(user_id, circle_id, detected_at);
CREATE INDEX IF NOT EXISTS idx_accident_events_status ON accident_events(status);
CREATE INDEX IF NOT EXISTS idx_accident_events_circle_time ON accident_events(circle_id, detected_at);

CREATE TABLE IF NOT EXISTS emergency_events (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  type TEXT NOT NULL CHECK (type IN ('MANUAL_SOS', 'ACCIDENT')),
  status TEXT NOT NULL CHECK (status IN ('DETECTED', 'COUNTDOWN', 'CANCELLED', 'ACTIVE', 'ACKNOWLEDGED', 'RESOLVED', 'FAILED')),
  latitude REAL,
  longitude REAL,
  accuracy REAL,
  triggered_at TEXT NOT NULL,
  acknowledged_at TEXT,
  resolved_at TEXT,
  failure_reason TEXT,
  metadata TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_emergency_events_user_circle ON emergency_events(user_id, circle_id, triggered_at);
CREATE INDEX IF NOT EXISTS idx_emergency_events_circle_status ON emergency_events(circle_id, status);
CREATE INDEX IF NOT EXISTS idx_emergency_events_status ON emergency_events(status);
