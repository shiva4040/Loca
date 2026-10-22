-- Migration 008: Safety Score (Phase 15)
-- Heuristic safety score logs and trip scores.

CREATE TABLE IF NOT EXISTS safety_scores (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  trip_id TEXT,
  score INTEGER,
  tier TEXT,
  status TEXT NOT NULL CHECK (status IN ('VALID', 'INSUFFICIENT_DATA')),
  data_quality TEXT NOT NULL CHECK (data_quality IN ('GOOD', 'LIMITED', 'INSUFFICIENT_DATA')),
  harsh_braking_count INTEGER NOT NULL DEFAULT 0,
  harsh_acceleration_count INTEGER NOT NULL DEFAULT 0,
  sharp_turns_count INTEGER NOT NULL DEFAULT 0,
  speeding_count INTEGER NOT NULL DEFAULT 0,
  total_distance_meters REAL NOT NULL DEFAULT 0,
  total_duration_seconds INTEGER NOT NULL DEFAULT 0,
  breakdown TEXT,
  calculated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_safety_scores_user_circle ON safety_scores(user_id, circle_id, calculated_at);
CREATE INDEX IF NOT EXISTS idx_safety_scores_trip_id ON safety_scores(trip_id);
