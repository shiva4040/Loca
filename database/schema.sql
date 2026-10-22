-- Loca SQLite Database Schema (Phases 1-15 Snapshot)
-- WAL mode, Foreign keys, and Busy Timeout are configured at connection time.

-- Migration tracking
CREATE TABLE IF NOT EXISTS _migrations (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  applied_at TEXT NOT NULL DEFAULT (datetime('now'))
);

-- 1. Users Table
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  email TEXT NOT NULL UNIQUE COLLATE NOCASE,
  password_hash TEXT NOT NULL,
  name TEXT NOT NULL,
  phone TEXT,
  avatar_url TEXT,
  member_id TEXT UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  last_login_at TEXT,
  is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1))
);

-- 2. Circles Table
CREATE TABLE IF NOT EXISTS circles (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  owner_id TEXT NOT NULL,
  invite_code TEXT UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 3. Circle Members Table
CREATE TABLE IF NOT EXISTS circle_members (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'MEMBER')),
  joined_at TEXT NOT NULL DEFAULT (datetime('now')),
  status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LEFT', 'REMOVED')),
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  UNIQUE (circle_id, user_id)
);

-- 4. Circle Invitations Table
CREATE TABLE IF NOT EXISTS circle_invitations (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  inviter_id TEXT NOT NULL,
  invitee_email TEXT NOT NULL COLLATE NOCASE,
  token TEXT NOT NULL UNIQUE,
  status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'CANCELLED')),
  expires_at TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  accepted_at TEXT,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (inviter_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 5. Refresh Tokens Table
CREATE TABLE IF NOT EXISTS refresh_tokens (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  expires_at TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  revoked_at TEXT,
  replaced_by_token_id TEXT,
  device_info TEXT,
  ip_address TEXT,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (replaced_by_token_id) REFERENCES refresh_tokens(id) ON DELETE SET NULL
);

-- 6. Sessions Table
CREATE TABLE IF NOT EXISTS sessions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  refresh_token_id TEXT,
  device_info TEXT,
  ip_address TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  last_seen_at TEXT NOT NULL DEFAULT (datetime('now')),
  expires_at TEXT NOT NULL,
  revoked_at TEXT,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (refresh_token_id) REFERENCES refresh_tokens(id) ON DELETE SET NULL
);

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

-- 9. Places Table (User saved places / safety landmarks)
CREATE TABLE IF NOT EXISTS places (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  created_by TEXT NOT NULL,
  name TEXT NOT NULL,
  latitude REAL NOT NULL CHECK(latitude >= -90.0 AND latitude <= 90.0),
  longitude REAL NOT NULL CHECK(longitude >= -180.0 AND longitude <= 180.0),
  radius REAL NOT NULL CHECK(radius > 0 AND radius <= 10000),
  address TEXT,
  type TEXT NOT NULL DEFAULT 'OTHER' CHECK(type IN ('HOME', 'WORK', 'SCHOOL', 'HOSPITAL', 'OTHER')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE CASCADE
);

-- 10. Geofences Table (Phase 11)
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

-- 11. Geofence States Table (Phase 11)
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

-- 12. Geofence Events Table (Phase 11)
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

-- 13. Trips Table (Phase 12)
CREATE TABLE IF NOT EXISTS trips (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  circle_id TEXT NOT NULL,
  started_at TEXT NOT NULL,
  ended_at TEXT,
  start_latitude REAL NOT NULL,
  start_longitude REAL NOT NULL,
  end_latitude REAL,
  end_longitude REAL,
  distance_meters REAL NOT NULL DEFAULT 0,
  duration_seconds INTEGER NOT NULL DEFAULT 0,
  average_speed REAL NOT NULL DEFAULT 0,
  max_speed REAL NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE
);

-- 14. Trip Points Table (Phase 12)
CREATE TABLE IF NOT EXISTS trip_points (
  id TEXT PRIMARY KEY,
  trip_id TEXT NOT NULL,
  latitude REAL NOT NULL,
  longitude REAL NOT NULL,
  speed REAL NOT NULL DEFAULT 0,
  bearing REAL,
  timestamp TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE
);

-- 15. Telemetry Records Table (Phase 13)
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

-- 16. Driving Events Table (Phase 14)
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

-- 17. Safety Scores (Phase 15)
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

-- 18. Accident Events (Phase 16)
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

-- 19. Emergency Events (Phases 17 & 18)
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

-- 20. Persistent Notifications (Phase 19)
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

-- 21. Processed Idempotency Keys (Phase 20)
CREATE TABLE IF NOT EXISTS processed_idempotency_keys (
  idempotency_key TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  resource_type TEXT NOT NULL,
  resource_id TEXT,
  response_body TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- Core Indexes
CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE INDEX IF NOT EXISTS idx_circles_owner_id ON circles(owner_id);
CREATE INDEX IF NOT EXISTS idx_circle_members_circle_id ON circle_members(circle_id);
CREATE INDEX IF NOT EXISTS idx_circle_members_user_id ON circle_members(user_id);
CREATE INDEX IF NOT EXISTS idx_circle_invitations_circle_id ON circle_invitations(circle_id);
CREATE INDEX IF NOT EXISTS idx_circle_invitations_invitee_email ON circle_invitations(invitee_email);
CREATE INDEX IF NOT EXISTS idx_circle_invitations_token ON circle_invitations(token);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_token_hash ON refresh_tokens(token_hash);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires_at ON refresh_tokens(expires_at);
CREATE INDEX IF NOT EXISTS idx_sessions_user_id ON sessions(user_id);

CREATE INDEX IF NOT EXISTS idx_locations_circle_id ON locations(circle_id);
CREATE INDEX IF NOT EXISTS idx_locations_user_id ON locations(user_id);
CREATE INDEX IF NOT EXISTS idx_locations_circle_user ON locations(circle_id, user_id);

CREATE INDEX IF NOT EXISTS idx_location_history_circle_user_time ON location_history(circle_id, user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_location_history_user_time ON location_history(user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_location_history_timestamp ON location_history(timestamp);

CREATE INDEX IF NOT EXISTS idx_places_circle_id ON places(circle_id);
CREATE INDEX IF NOT EXISTS idx_places_created_by ON places(created_by);

CREATE INDEX IF NOT EXISTS idx_geofences_circle_id ON geofences(circle_id);
CREATE INDEX IF NOT EXISTS idx_geofences_place_id ON geofences(place_id);
CREATE INDEX IF NOT EXISTS idx_geofence_states_circle_user ON geofence_states(circle_id, user_id);
CREATE INDEX IF NOT EXISTS idx_geofence_events_circle_user ON geofence_events(circle_id, user_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_geofence_events_place ON geofence_events(place_id, timestamp);

CREATE INDEX IF NOT EXISTS idx_trips_user_circle ON trips(user_id, circle_id);
CREATE INDEX IF NOT EXISTS idx_trips_status ON trips(status);
CREATE INDEX IF NOT EXISTS idx_trips_started_at ON trips(started_at);
CREATE INDEX IF NOT EXISTS idx_trip_points_trip_id ON trip_points(trip_id, timestamp);

CREATE INDEX IF NOT EXISTS idx_telemetry_user_circle_time ON telemetry_records(user_id, circle_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_telemetry_timestamp ON telemetry_records(timestamp);

CREATE INDEX IF NOT EXISTS idx_driving_events_user_circle ON driving_events(user_id, circle_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_driving_events_trip_id ON driving_events(trip_id);
CREATE INDEX IF NOT EXISTS idx_driving_events_type ON driving_events(event_type);

CREATE INDEX IF NOT EXISTS idx_safety_scores_user_circle ON safety_scores(user_id, circle_id, calculated_at);
CREATE INDEX IF NOT EXISTS idx_safety_scores_trip_id ON safety_scores(trip_id);

CREATE INDEX IF NOT EXISTS idx_accident_events_user_circle ON accident_events(user_id, circle_id, detected_at);
CREATE INDEX IF NOT EXISTS idx_accident_events_status ON accident_events(status);
CREATE INDEX IF NOT EXISTS idx_accident_events_circle_time ON accident_events(circle_id, detected_at);

CREATE INDEX IF NOT EXISTS idx_emergency_events_user_circle ON emergency_events(user_id, circle_id, triggered_at);
CREATE INDEX IF NOT EXISTS idx_emergency_events_circle_status ON emergency_events(circle_id, status);
CREATE INDEX IF NOT EXISTS idx_emergency_events_status ON emergency_events(status);

CREATE INDEX IF NOT EXISTS idx_notifications_user_read ON notifications(user_id, is_read, created_at);
CREATE INDEX IF NOT EXISTS idx_notifications_circle ON notifications(circle_id, created_at);
CREATE INDEX IF NOT EXISTS idx_notifications_dedup ON notifications(user_id, entity_id, type);

CREATE INDEX IF NOT EXISTS idx_idempotency_user ON processed_idempotency_keys(user_id, created_at);

-- 22. Circle Join Codes
CREATE TABLE IF NOT EXISTS circle_join_codes (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  creator_id TEXT NOT NULL,
  code TEXT NOT NULL,
  code_hash TEXT NOT NULL UNIQUE,
  max_uses INTEGER DEFAULT NULL,
  uses_count INTEGER NOT NULL DEFAULT 0,
  expires_at TEXT,
  is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  revoked_at TEXT,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (creator_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_circle_join_codes_hash ON circle_join_codes(code_hash);
CREATE INDEX IF NOT EXISTS idx_circle_join_codes_circle_id ON circle_join_codes(circle_id);

-- 23. Circle Join Requests
CREATE TABLE IF NOT EXISTS circle_join_requests (
  id TEXT PRIMARY KEY,
  circle_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  join_code_id TEXT,
  status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  reviewed_at TEXT,
  reviewed_by TEXT,
  FOREIGN KEY (circle_id) REFERENCES circles(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL,
  FOREIGN KEY (join_code_id) REFERENCES circle_join_codes(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_circle_join_requests_circle ON circle_join_requests(circle_id);
CREATE INDEX IF NOT EXISTS idx_circle_join_requests_user ON circle_join_requests(user_id);

-- 24. Place Visits Table (Phase 7 Visit Analytics & Durations)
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

-- 25. Tracking Sessions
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

-- 26. Tracking Session Events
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

-- 27. Activity Timeline Events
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



