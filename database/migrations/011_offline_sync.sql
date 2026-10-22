-- Migration 011: Offline Synchronization Idempotency (Phase 20)
-- Tracks processed idempotency keys to safely de-duplicate offline synchronizations.

CREATE TABLE IF NOT EXISTS processed_idempotency_keys (
  idempotency_key TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  resource_type TEXT NOT NULL,
  resource_id TEXT,
  response_body TEXT,
  created_at TEXT NOT NULL DEFAULT (datetime('now')),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_idempotency_user ON processed_idempotency_keys(user_id, created_at);
