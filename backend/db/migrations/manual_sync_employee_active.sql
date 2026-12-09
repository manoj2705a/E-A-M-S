-- Manual MySQL Migration: Synchronize `employees.active` from legacy `employees.enabled`
--
-- IMPORTANT:
-- 1. Verify a valid backup of `eams_db` exists BEFORE running any statement below.
-- 2. Do NOT execute this script automatically; run manually in MySQL after backup verification.
-- 3. This script preserves all existing employee records, IDs, emails, BCrypt password hashes,
--    roles, attendance records, and keeps the legacy `enabled` column intact.

START TRANSACTION;

-- Copy legacy `enabled = 1` status into `active` for rows added/initialized with active = 0
-- during Hibernate ddl-auto=update column addition. Rows intentionally disabled (enabled = 0)
-- remain active = 0.
UPDATE employees
SET active = b'1'
WHERE enabled = 1
  AND active = b'0';

COMMIT;

-- Ensure future direct SQL inserts default `active` to enabled (1)
ALTER TABLE employees
    MODIFY COLUMN active bit(1) NOT NULL DEFAULT b'1';
