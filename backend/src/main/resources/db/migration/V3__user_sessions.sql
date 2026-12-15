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
        ('id'),
        ('user_id'),
        ('refresh_token_hash'),
        ('issued_at'),
        ('expires_at'),
        ('revoked_at'),
        ('device_label'),
        ('ip_address')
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
            id,
            user_id,
            refresh_token_hash,
            issued_at,
            expires_at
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
