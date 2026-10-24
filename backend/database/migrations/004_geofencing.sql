-- Migration 004: Geofencing (Phase 11)
-- Associates geofences with Places, tracks user geofence state and boundary events.

-- 1. Geofences configuration table
CREATE TABLE IF NOT EXISTS geofences (
  id TEXT PRIMARY KEY,
  place_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
  radius REAL NOT NULL CHECK (radius > 0 AND radius <= 10000),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  UNIQUE(place_id)
);

-- 2. Current geofence state per user per geofence
CREATE TABLE IF NOT EXISTS geofence_states (
  id TEXT PRIMARY KEY,
  geofence_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  state TEXT NOT NULL DEFAULT 'UNKNOWN' CHECK (state IN ('INSIDE', 'OUTSIDE', 'UNKNOWN')),
  last_evaluated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (geofence_id) REFERENCES geofences(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  UNIQUE(geofence_id, user_id)
);

-- 3. Geofence transition events history
CREATE TABLE IF NOT EXISTS geofence_events (
  id TEXT PRIMARY KEY,
  geofence_id TEXT NOT NULL,
  place_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  event_type TEXT NOT NULL CHECK (event_type IN ('PLACE_ENTER', 'PLACE_EXIT')),
  latitude REAL NOT NULL,
  longitude REAL NOT NULL,
  distance REAL NOT NULL,
  accuracy REAL,
  timestamp TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (geofence_id) REFERENCES geofences(id) ON DELETE CASCADE,
  FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_geofences_circle_id ON geofences(circle_id);
CREATE INDEX IF NOT EXISTS idx_geofences_place_id ON geofences(place_id);
CREATE INDEX IF NOT EXISTS idx_geofence_states_circle_user ON geofence_states(circle_id, user_id);
CREATE INDEX IF NOT EXISTS idx_geofence_events_circle_user ON geofence_events(circle_id, user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_geofence_events_place ON geofence_events(place_id, timestamp);
