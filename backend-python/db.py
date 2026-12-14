import os
import sqlite3
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
DEFAULT_DB_PATH = ROOT_DIR / "database" / "loca.db"
MIGRATIONS_DIR = ROOT_DIR / "database" / "migrations"


def get_db_path() -> Path:
    custom = os.getenv("DATABASE_PATH")
    if custom:
        return Path(custom).resolve()
    return DEFAULT_DB_PATH


def get_connection() -> sqlite3.Connection:
    db_path = get_db_path()
    db_path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(db_path), check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    conn.execute("PRAGMA journal_mode = WAL;")
    conn.execute("PRAGMA busy_timeout = 5000;")
    return conn


def init_database() -> None:
    conn = get_connection()
    try:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS _migrations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                applied_at TEXT NOT NULL DEFAULT (datetime('now'))
            );
            """
        )
        conn.commit()

        if MIGRATIONS_DIR.exists():
            sql_files = sorted(f for f in MIGRATIONS_DIR.iterdir() if f.suffix == ".sql")
            for sql_file in sql_files:
                row = conn.execute(
                    "SELECT id FROM _migrations WHERE name = ?", (sql_file.name,)
                ).fetchone()
                if row is None:
                    sql_text = sql_file.read_text(encoding="utf-8")
                    conn.executescript(sql_text)
                    conn.execute(
                        "INSERT INTO _migrations (name) VALUES (?)", (sql_file.name,)
                    )
                    conn.commit()
    finally:
        conn.close()
