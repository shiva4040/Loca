import Database from 'better-sqlite3';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { config } from './env.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

let dbInstance = null;

export function getDb() {
  if (!dbInstance) {
    throw new Error('Database not initialized. Call initDatabase() first.');
  }
  return dbInstance;
}

export function initDatabase() {
  if (dbInstance) {
    return dbInstance;
  }

  const dbFilePath = config.databasePath;
  const dbDir = path.dirname(dbFilePath);

  if (!fs.existsSync(dbDir)) {
    fs.mkdirSync(dbDir, { recursive: true });
  }

  try {
    const db = new Database(dbFilePath, {
      // verbose: config.nodeEnv === 'development' ? console.log : null
    });

    // Enforce SQLite Pragmas
    db.pragma('foreign_keys = ON');
    db.pragma('journal_mode = WAL');
    db.pragma('busy_timeout = 5000');
    db.pragma('synchronous = NORMAL');

    dbInstance = db;

    // Run migrations
    runMigrations(db);

    return dbInstance;
  } catch (error) {
    console.error(`[Database Error] Failed to initialize SQLite database at ${dbFilePath}:`, error.message);
    throw error;
  }
}

function runMigrations(db) {
  // Ensure migration tracking table exists
  db.exec(`
    CREATE TABLE IF NOT EXISTS _migrations (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL UNIQUE,
      applied_at TEXT NOT NULL DEFAULT (datetime('now'))
    );
  `);

  const migrationCandidates = [
    path.resolve(__dirname, '../../database/migrations'),
    path.resolve(__dirname, '../../../database/migrations'),
    path.resolve(process.cwd(), 'database/migrations'),
    path.resolve(process.cwd(), '../database/migrations')
  ];
  const migrationsDir = migrationCandidates.find(d => fs.existsSync(d));
  if (!migrationsDir) {
    console.warn('[Database] No migrations directory found. Checked:', migrationCandidates);
    return;
  }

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

      // Execute migration inside a transaction
      const applyMigration = db.transaction(() => {
        db.exec(sql);
        insertMigrationStmt.run(file);
      });

      applyMigration();
      console.log(`[Database Migration] Applied: ${file}`);
    }
  }
}

export function closeDb() {
  if (dbInstance) {
    try {
      dbInstance.close();
      console.log('[Database] SQLite connection closed.');
    } catch (err) {
      console.error('[Database Error] Error closing SQLite connection:', err.message);
    } finally {
      dbInstance = null;
    }
  }
}
