-- Migration 003: Places Table (Phase 10)
-- WAL mode, Foreign keys, and Busy Timeout are configured at connection time.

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

CREATE INDEX IF NOT EXISTS idx_places_circle_id ON places(circle_id);
CREATE INDEX IF NOT EXISTS idx_places_created_by ON places(created_by);
