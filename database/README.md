# Loca Database Layer

This directory contains the database definitions, migration scripts, and seed files for the Loca platform.

## Architecture

- **Engine:** SQLite with WAL (`PRAGMA journal_mode = WAL;`) and Foreign Key enforcement (`PRAGMA foreign_keys = ON;`).
- `schema.sql` - Snapshot of core relational tables (`users`, `circles`, `circle_members`, `circle_invitations`, `refresh_tokens`, `sessions`).
- `migrations/001_initial_schema.sql` - Reproducible initial migration.
- `seed/` - Reserved for environment-controlled test seeds (no hardcoded credentials or mock GPS).

## Setup & Migrations

Migrations run automatically upon backend startup via `initDatabase()` in `backend/src/config/database.js`.
