-- Migration 017: Phone Impact, Drop, Crash & Damage Detection Events (Phase 14)
-- Records multi-class impact telemetry, sensor evidence summaries, honest confidence levels, and user safety confirmations.

CREATE TABLE IF NOT EXISTS impact_events (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  device_id TEXT,
  event_type TEXT NOT NULL CHECK (event_type IN (
    'NORMAL_MOTION',
    'MINOR_IMPACT',
    'POSSIBLE_PHONE_DROP',
    'POSSIBLE_DEVICE_DAMAGE',
    'POSSIBLE_VEHICLE_COLLISION',
    'POSSIBLE_FALL',
    'HARD_BRAKING',
    'INDETERMINATE'
  )),
  detected_at TEXT NOT NULL,
  received_at TEXT NOT NULL DEFAULT (datetime('now')),
  confidence_score REAL NOT NULL CHECK (confidence_score >= 0.0 AND confidence_score <= 1.0),
  confidence_kind TEXT NOT NULL DEFAULT 'HEURISTIC' CHECK (confidence_kind IN ('HEURISTIC', 'CALIBRATED_ML', 'RULE_BASED')),
  severity TEXT NOT NULL DEFAULT 'LOW' CHECK (severity IN ('LOW', 'MODERATE', 'HIGH', 'CRITICAL')),
  evidence_summary TEXT,
  location_latitude REAL,
  location_longitude REAL,
  location_accuracy_m REAL,
  location_timestamp TEXT,
  user_response TEXT NOT NULL DEFAULT 'PENDING' CHECK (user_response IN (
    'PENDING',
    'USER_SAFE',
    'NO_DAMAGE',
    'PHONE_DAMAGED',
    'NEED_HELP',
    'DISMISSED',
    'TIMEOUT'
  )),
  escalation_status TEXT NOT NULL DEFAULT 'NONE' CHECK (escalation_status IN (
    'NONE',
    'COUNTDOWN',
    'ALERT_SENT',
    'CANCELLED',
    'RESOLVED'
  )),
  delivery_status TEXT NOT NULL DEFAULT 'SYNCED' CHECK (delivery_status IN ('SYNCED', 'CONFIRMED', 'FAILED')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_impact_events_user_circle ON impact_events(user_id, circle_id, detected_at DESC);
CREATE INDEX IF NOT EXISTS idx_impact_events_type ON impact_events(event_type);
CREATE INDEX IF NOT EXISTS idx_impact_events_circle_time ON impact_events(circle_id, detected_at DESC);
CREATE INDEX IF NOT EXISTS idx_impact_events_severity ON impact_events(severity, user_response);
