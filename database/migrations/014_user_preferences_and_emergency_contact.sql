-- Migration 014: Add user preferences, speed threshold, and emergency contact details
ALTER TABLE users ADD COLUMN emergency_contact_name TEXT;
ALTER TABLE users ADD COLUMN emergency_contact_phone TEXT;
ALTER TABLE users ADD COLUMN speed_unit TEXT NOT NULL DEFAULT 'kmh';
ALTER TABLE users ADD COLUMN location_sharing_enabled INTEGER NOT NULL DEFAULT 1;
ALTER TABLE users ADD COLUMN driving_alerts_enabled INTEGER NOT NULL DEFAULT 1;
ALTER TABLE users ADD COLUMN speed_threshold_kmh REAL NOT NULL DEFAULT 90.0;
