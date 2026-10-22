import assert from 'assert';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import Database from 'better-sqlite3';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const migrationsDir = path.resolve(__dirname, '../../database/migrations');

function runMigrations(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS _migrations (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL UNIQUE,
      applied_at TEXT NOT NULL DEFAULT (datetime('now'))
    );
  `);

  const migrationFiles = fs
    .readdirSync(migrationsDir)
    .filter((f) => f.endsWith('.sql'))
    .sort();

  const getMigrationStmt = db.prepare('SELECT id FROM _migrations WHERE name = ?');
  const insertMigrationStmt = db.prepare('INSERT INTO _migrations (name) VALUES (?)');

  for (const file of migrationFiles) {
    const applied = getMigrationStmt.get(file);
    if (!applied) {
      const filePath = path.join(migrationsDir, file);
      const sql = fs.readFileSync(filePath, 'utf-8');

      const applyMigration = db.transaction(() => {
        db.exec(sql);
        insertMigrationStmt.run(file);
      });

      applyMigration();
    }
  }
}

async function testFreshDatabase() {
  console.log('--- TEST 1: Fresh Database Migration ---');
  const tempDbPath = path.resolve(__dirname, 'temp_fresh_test.db');
  if (fs.existsSync(tempDbPath)) fs.unlinkSync(tempDbPath);

  const db = new Database(tempDbPath);
  db.pragma('foreign_keys = ON');

  runMigrations(db);

  const expectedTables = [
    '_migrations',
    'users',
    'circles',
    'circle_members',
    'locations',
    'location_history',
    'places',
    'geofences',
    'geofence_states',
    'geofence_events',
    'trips',
    'trip_points',
    'telemetry_records',
    'driving_events',
    'safety_scores',
    'accident_events',
    'notifications',
    'processed_idempotency_keys',
    'circle_join_codes',
    'circle_join_requests',
    'place_visits',
    'tracking_sessions',
    'tracking_session_events',
    'timeline_events'
  ];

  const tables = db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all().map(t => t.name);
  for (const expected of expectedTables) {
    assert(tables.includes(expected), `Missing expected table: ${expected}`);
  }

  const allSqlFiles = fs.readdirSync(migrationsDir).filter(f => f.endsWith('.sql'));
  const migrationCount = db.prepare('SELECT count(*) as count FROM _migrations').get().count;
  assert.strictEqual(migrationCount, allSqlFiles.length, `Expected ${allSqlFiles.length} migrations, found ${migrationCount}`);

  db.close();
  if (fs.existsSync(tempDbPath)) fs.unlinkSync(tempDbPath);
  console.log(`✔ Fresh database successfully migrated all ${allSqlFiles.length} versioned migrations.`);
}

async function testUpgradeDatabase() {
  console.log('--- TEST 2: Existing Database Upgrade (Pre-015 to 016) ---');
  const tempDbPath = path.resolve(__dirname, 'temp_upgrade_test.db');
  if (fs.existsSync(tempDbPath)) fs.unlinkSync(tempDbPath);

  const db = new Database(tempDbPath);
  db.pragma('foreign_keys = ON');

  db.exec(`
    CREATE TABLE IF NOT EXISTS _migrations (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL UNIQUE,
      applied_at TEXT NOT NULL DEFAULT (datetime('now'))
    );
  `);

  // Apply migrations 001 to 014 manually
  const migrationFiles = fs
    .readdirSync(migrationsDir)
    .filter((f) => f.endsWith('.sql'))
    .sort()
    .slice(0, 14); // Exclude 015 & 016

  const insertMigrationStmt = db.prepare('INSERT INTO _migrations (name) VALUES (?)');
  for (const file of migrationFiles) {
    const filePath = path.join(migrationsDir, file);
    const sql = fs.readFileSync(filePath, 'utf-8');
    db.exec(sql);
    insertMigrationStmt.run(file);
  }

  // Insert dummy existing data before upgrade
  const now = new Date().toISOString();
  db.prepare(`
    INSERT INTO users (id, name, email, password_hash, created_at, updated_at)
    VALUES ('u1', 'Existing User', 'user@loca.app', 'hash123', ?, ?)
  `).run(now, now);

  db.prepare(`
    INSERT INTO circles (id, name, owner_id, created_at, updated_at)
    VALUES ('c1', 'Family Circle', 'u1', ?, ?)
  `).run(now, now);

  db.prepare(`
    INSERT INTO places (id, circle_id, name, latitude, longitude, radius, type, created_by, created_at, updated_at)
    VALUES ('p1', 'c1', 'Home', 12.9716, 77.5946, 150, 'HOME', 'u1', ?, ?)
  `).run(now, now);

  // Now run full migration runner (should detect and apply 015 and 016)
  runMigrations(db);

  // Verify 015 and 016 are recorded
  const migration015 = db.prepare("SELECT name FROM _migrations WHERE name = '015_place_visits.sql'").get();
  assert(migration015, 'Migration 015 was not applied during upgrade');

  const migration016 = db.prepare("SELECT name FROM _migrations WHERE name = '016_tracking_sessions_and_timeline.sql'").get();
  assert(migration016, 'Migration 016 was not applied during upgrade');

  // Verify existing data preserved
  const user = db.prepare('SELECT name FROM users WHERE id = ?').get('u1');
  assert.strictEqual(user.name, 'Existing User', 'Existing user data corrupted during migration');

  // Verify new place_visits table works with existing entities
  db.prepare(`
    INSERT INTO place_visits (
      id, place_id, circle_id, user_id, arrival_at, departure_at, duration_seconds,
      entry_confidence, exit_confidence, visit_status, created_at, updated_at
    ) VALUES ('v1', 'p1', 'c1', 'u1', ?, ?, 1800, 1.0, 0.95, 'COMPLETED', ?, ?)
  `).run(now, now, now, now);

  const visit = db.prepare('SELECT id, duration_seconds FROM place_visits WHERE id = ?').get('v1');
  assert.strictEqual(visit.id, 'v1');
  assert.strictEqual(visit.duration_seconds, 1800);

  // Verify new tracking_sessions table works with existing entities
  db.prepare(`
    INSERT INTO tracking_sessions (
      id, user_id, start_time, final_state, duration_seconds, paused_duration_seconds,
      active_duration_seconds, created_at, updated_at
    ) VALUES ('ts1', 'u1', ?, 'ACTIVE', 0, 0, 0, ?, ?)
  `).run(now, now, now);

  const session = db.prepare('SELECT id, final_state FROM tracking_sessions WHERE id = ?').get('ts1');
  assert.strictEqual(session.id, 'ts1');
  assert.strictEqual(session.final_state, 'ACTIVE');

  db.close();
  if (fs.existsSync(tempDbPath)) fs.unlinkSync(tempDbPath);
  console.log('✔ Upgraded database preserved existing data and successfully added 015 & 016 migrations.');
}


async function main() {
  await testFreshDatabase();
  await testUpgradeDatabase();
  console.log('\n======================================================');
  console.log('✅ ALL MIGRATION TESTS (FRESH & UPGRADE) PASSED!');
  console.log('======================================================');
}

main().catch(err => {
  console.error('❌ MIGRATION TEST FAILED:', err);
  process.exit(1);
});
