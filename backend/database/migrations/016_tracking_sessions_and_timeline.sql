-- Migration 016: Tracking Sessions, Events and Activity Timeline (Phases 6-8)
-- Records durable tracking sessions, pause/resume intervals, connection telemetry, and chronological activity timeline.

CREATE TABLE IF NOT EXISTS tracking_sessions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  start_time TEXT NOT NULL,
  stop_time TEXT,
  last_gps_fix_time TEXT,
  last_upload_time TEXT,
  final_state TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (final_state IN ('ACTIVE', 'PAUSED', 'STOPPED', 'INTERRUPTED')),
  duration_seconds INTEGER NOT NULL DEFAULT 0,
  paused_duration_seconds INTEGER NOT NULL DEFAULT 0,
  active_duration_seconds INTEGER NOT NULL DEFAULT 0,
  end_reason TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_tracking_sessions_user ON tracking_sessions(user_id, start_time DESC);
CREATE INDEX IF NOT EXISTS idx_tracking_sessions_state ON tracking_sessions(user_id, final_state);

CREATE TABLE IF NOT EXISTS tracking_session_events (
  id TEXT PRIMARY KEY,
  session_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  event_type TEXT NOT NULL CHECK (event_type IN ('START', 'PAUSE', 'RESUME', 'STOP', 'CONNECTION_LOST', 'CONNECTION_RESTORED', 'GPS_LOST', 'GPS_RESTORED')),
  timestamp TEXT NOT NULL,
  metadata TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (session_id) REFERENCES tracking_sessions(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_session_events_session ON tracking_session_events(session_id, timestamp ASC);
CREATE INDEX IF NOT EXISTS idx_session_events_user ON tracking_session_events(user_id, timestamp DESC);

CREATE TABLE IF NOT EXISTS timeline_events (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  event_type TEXT NOT NULL,
  title TEXT NOT NULL,
  description TEXT,
  timestamp TEXT NOT NULL,
  source TEXT NOT NULL DEFAULT 'OBSERVED',
  metadata TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_timeline_events_circle ON timeline_events(circle_id, timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_timeline_events_circle_user ON timeline_events(circle_id, user_id, timestamp DESC);
