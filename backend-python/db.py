import os
import re
import sqlite3
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
DEFAULT_DB_PATH = ROOT_DIR / "database" / "loca.db"
MIGRATIONS_DIR = ROOT_DIR / "database" / "migrations"


def is_postgres() -> bool:
    url = (os.getenv("DATABASE_URL") or os.getenv("SUPABASE_DB_URL") or "").strip()
    return url.startswith("postgres://") or url.startswith("postgresql://")


def _get_postgres_url() -> str:
    url = (os.getenv("DATABASE_URL") or os.getenv("SUPABASE_DB_URL") or "").strip()
    if url.startswith("postgres://"):
        url = "postgresql://" + url[len("postgres://"):]
    return url


def _translate_sql_to_pg(sql: str) -> str:
    out = sql.replace("datetime('now')", "CURRENT_TIMESTAMP")
    if "INSERT OR IGNORE INTO" in out:
        out = out.replace("INSERT OR IGNORE INTO", "INSERT INTO", 1)
        out = out.rstrip().rstrip(";") + " ON CONFLICT DO NOTHING"
    if "INSERT OR REPLACE INTO password_reset_otps" in out:
        out = (
            "INSERT INTO password_reset_otps (email, otp, expires_at) VALUES (%s, %s, %s) "
            "ON CONFLICT (email) DO UPDATE SET otp = EXCLUDED.otp, expires_at = EXCLUDED.expires_at"
        )
    else:
        # Replace SQLite ? placeholders with psycopg %s placeholders
        out = re.sub(r"\?", "%s", out)
    # Postgres boolean/int compatibility for CREATE TABLE IF NOT EXISTS password_reset_otps
    out = out.replace("expires_at INTEGER NOT NULL", "expires_at BIGINT NOT NULL")
    return out


class _PgCursorWrapper:
    def __init__(self, cur) -> None:
        self._cur = cur

    def fetchone(self):
        return self._cur.fetchone()

    def fetchall(self):
        return self._cur.fetchall()


class _PgConnWrapper:
    def __init__(self, conn) -> None:
        self._conn = conn

    def execute(self, sql: str, params=()):
        pg_sql = _translate_sql_to_pg(sql)
        cur = self._conn.cursor()
        cur.execute(pg_sql, tuple(params) if params is not None else ())
        return _PgCursorWrapper(cur)

    def commit(self) -> None:
        self._conn.commit()

    def close(self) -> None:
        self._conn.close()


def get_db_path() -> Path:
    custom = os.getenv("DATABASE_PATH")
    if custom:
        return Path(custom).resolve()
    return DEFAULT_DB_PATH


def get_connection():
    if is_postgres():
        import psycopg
        from psycopg.rows import dict_row

        conn = psycopg.connect(_get_postgres_url(), row_factory=dict_row, connect_timeout=10)
        return _PgConnWrapper(conn)

    db_path = get_db_path()
    db_path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(db_path), check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    conn.execute("PRAGMA journal_mode = WAL;")
    conn.execute("PRAGMA busy_timeout = 5000;")
    return conn


def init_database() -> None:
    if is_postgres():
        # Schema is managed via Supabase migrations (pivagxxoskycvtorbeyn)
        return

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
