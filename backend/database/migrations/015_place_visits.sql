-- Migration 015: Saved Place Visits and Duration Tracking (Phase 7)
-- Records member visits to saved places, entry/exit confidence, duration, and tracking gap telemetry.

CREATE TABLE IF NOT EXISTS place_visits (
  id TEXT PRIMARY KEY,
  place_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  arrival_at TEXT NOT NULL,
  departure_at TEXT,
  duration_seconds INTEGER,
  entry_confidence REAL NOT NULL DEFAULT 1.0,
  exit_confidence REAL,
  location_evidence TEXT,
  event_source TEXT NOT NULL DEFAULT 'GPS',
  tracking_gap_minutes INTEGER NOT NULL DEFAULT 0,
  visit_status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (visit_status IN ('ACTIVE', 'COMPLETED', 'INTERRUPTED', 'UNCERTAIN')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_place_visits_circle_user ON place_visits(circle_id, user_id, arrival_at);
CREATE INDEX IF NOT EXISTS idx_place_visits_place_user ON place_visits(place_id, user_id, visit_status);
CREATE INDEX IF NOT EXISTS idx_place_visits_arrival ON place_visits(arrival_at);
