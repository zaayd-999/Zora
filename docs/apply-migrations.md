# Applying database migrations manually

These are operator-run SQL steps. The application has Flyway disabled and will not migrate the database. Do not apply V1 to the existing live database.

## 1. Back up first

Create and verify a restorable Supabase/Postgres backup before changing schema. Confirm the backup includes `users`, `email_verification_codes`, and all `user_sessions` rows. Do not continue until the backup is complete.

## 2. Apply V2, then V3

Paste and run each block separately in the Supabase SQL editor.

### Server registrations (V6)

On the existing Zora Supabase project, the Oracle and SSH tables predate V4. Apply `V6__align_server_registrations.sql` directly after confirming these tables exist. V4 assumes different owner column names. For a fresh database or an installation already using V4, follow the numbered migrations through V6. Deploy the updated repository together with V6. On an existing V4 installation, pause server-registration requests during the column renames and backend rollout.

Verify that `servers_oracle` has `user_id`, `oracle_username`, and `password_encrypted`. The backend role needs select, insert, update, and delete access. Use the production profile or explicitly set `SPRING_FLYWAY_ENABLED=false` for a manually managed database.

### Cookie sessions and password recovery (V7)

Before starting this merged backend, apply `backend/src/main/resources/db/migration/V7__friend_auth_devices_and_recovery.sql` to a reviewed backup or staging database, then to the target database. It adds `devices`, `user_verification_codes`, and `user_sessions.device_id`; it does not delete existing users, roles, or sessions. Verify the new tables and column exist before deploying. The backend startup check will reject a database still at V6. Existing users must sign in again to receive the new device-bound cookies. Serve the application over HTTPS outside localhost so secure cookies work.

### Optional SSH access for Oracle servers (V8)

After verifying a restorable backup, apply `backend/src/main/resources/db/migration/V8__oracle_server_ssh.sql` in the Supabase SQL editor before starting the updated backend. Existing rows are preserved and their SSH settings remain empty. Verify `servers_oracle` now has `ssh_host`, `ssh_port`, `ssh_username`, `ssh_host_fingerprint`, and `ssh_private_key_encrypted`. Keep the configured `ZORA_SERVER_CREDENTIAL_KEY` stable because it encrypts the SSH private keys. The SSH connection test requires an SSH service on the target host, a valid operating system user and key, and a fingerprint checked on that host. RMAN execution is a separate later step.


### V2 — roles and recovery purpose

```sql
BEGIN;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS role VARCHAR(20);

UPDATE users
SET role = CASE
    WHEN username = 'zaayd_kaiche' THEN 'admin'
    ELSE COALESCE(role, 'viewer')
END;

    DO $$
    BEGIN
        IF NOT EXISTS (SELECT 1 FROM users WHERE username = 'zaayd_kaiche') THEN
            RAISE EXCEPTION 'Expected existing user zaayd_kaiche was not found; refusing to assign roles.';
        END IF;
    END $$;

ALTER TABLE users
    ALTER COLUMN role SET DEFAULT 'viewer',
    ALTER COLUMN role SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'users_role_check'
          AND conrelid = 'users'::regclass
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT users_role_check CHECK (role IN ('admin', 'viewer'));
    END IF;
END $$;

ALTER TABLE email_verification_codes
    ADD COLUMN IF NOT EXISTS purpose VARCHAR(32);

UPDATE email_verification_codes
SET purpose = 'registration'
WHERE purpose IS NULL;

ALTER TABLE email_verification_codes
    ALTER COLUMN purpose SET DEFAULT 'registration',
    ALTER COLUMN purpose SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'email_verification_codes_purpose_check'
          AND conrelid = 'email_verification_codes'::regclass
    ) THEN
        ALTER TABLE email_verification_codes
            ADD CONSTRAINT email_verification_codes_purpose_check
            CHECK (purpose IN ('registration', 'password_recovery'));
    END IF;
END $$;

COMMIT;
```

### V3 — migrate refresh sessions

V3 preserves existing `user_sessions` rows, including revoked rows. It adds the nullable `device_label` and `ip_address` columns if an existing table lacks them, and copies the legacy `users.refresh_token_hash` into a session before dropping that column. The legacy token hash is assigned a seven-day expiry, matching the current session service. If V3 reports other missing required columns, stop and inspect the table rather than altering or dropping its rows.

```sql
BEGIN;

CREATE TABLE IF NOT EXISTS user_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    refresh_token_hash VARCHAR(255) NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    device_label VARCHAR(255),
    ip_address INET
);

ALTER TABLE user_sessions
    ADD COLUMN IF NOT EXISTS device_label VARCHAR(255),
    ADD COLUMN IF NOT EXISTS ip_address INET;

DO $$
DECLARE
    missing_columns TEXT;
BEGIN
    SELECT string_agg(required.column_name, ', ')
    INTO missing_columns
    FROM (VALUES
        ('id'), ('user_id'), ('refresh_token_hash'), ('issued_at'),
        ('expires_at'), ('revoked_at'), ('device_label'), ('ip_address')
    ) AS required(column_name)
    WHERE NOT EXISTS (
        SELECT 1
        FROM information_schema.columns column_info
        WHERE column_info.table_schema = current_schema()
          AND column_info.table_name = 'user_sessions'
          AND column_info.column_name = required.column_name
    );

    IF missing_columns IS NOT NULL THEN
        RAISE EXCEPTION 'Existing user_sessions table is incompatible; missing columns: %', missing_columns;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_user_sessions_user_id
    ON user_sessions (user_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_user_sessions_refresh_token_hash
    ON user_sessions (refresh_token_hash);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'users'
          AND column_name = 'refresh_token_hash'
    ) THEN
        INSERT INTO user_sessions (
            id, user_id, refresh_token_hash, issued_at, expires_at
        )
        SELECT
            gen_random_uuid(),
            users.id,
            users.refresh_token_hash,
            now(),
            now() + interval '7 days'
        FROM users
        WHERE users.refresh_token_hash IS NOT NULL
        ON CONFLICT (refresh_token_hash) DO NOTHING;

        ALTER TABLE users DROP COLUMN refresh_token_hash;
    END IF;
END $$;

COMMIT;
```

## 3. Verify

### Users columns

```sql
SELECT column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND table_name = 'users'
ORDER BY ordinal_position;
```

### User-session structure and preserved rows

```sql
SELECT column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND table_name = 'user_sessions'
ORDER BY ordinal_position;

SELECT count(*) AS total_sessions,
       count(*) FILTER (WHERE revoked_at IS NOT NULL) AS revoked_sessions
FROM user_sessions;
```

### Existing account role

```sql
SELECT username, role
FROM users
WHERE username = 'zaayd_kaiche';
```

Expected role: `admin`.

## 4. Rollback SQL

Rollback only if the application has not started depending on these columns. Take another backup first.

### Roll back V3

This restores the legacy column from one currently active session per user, but intentionally retains `user_sessions` and all its rows. A single legacy hash cannot represent multiple device sessions; deleting the table would lose session and revoked-row history.

```sql
BEGIN;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS refresh_token_hash VARCHAR(255);

WITH latest_active_session AS (
    SELECT DISTINCT ON (user_id)
           user_id, refresh_token_hash
    FROM user_sessions
    WHERE revoked_at IS NULL
      AND expires_at > now()
    ORDER BY user_id, issued_at DESC
)
UPDATE users
SET refresh_token_hash = latest_active_session.refresh_token_hash
FROM latest_active_session
WHERE users.id = latest_active_session.user_id;

DROP INDEX IF EXISTS idx_user_sessions_refresh_token_hash;
DROP INDEX IF EXISTS idx_user_sessions_user_id;

COMMIT;
```

### Roll back V2

Run after rolling back V3. This removes V2-added constraints and columns. Role and recovery-purpose values added by V2 will be discarded.

```sql
BEGIN;

ALTER TABLE users
    DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users
    DROP COLUMN IF EXISTS role;

ALTER TABLE email_verification_codes
    DROP CONSTRAINT IF EXISTS email_verification_codes_purpose_check;
ALTER TABLE email_verification_codes
    DROP COLUMN IF EXISTS purpose;

COMMIT;
```
