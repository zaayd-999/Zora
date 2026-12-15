CREATE TABLE IF NOT EXISTS devices (
    id UUID PRIMARY KEY,
    device_name VARCHAR(255) NOT NULL,
    device_type VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL
);

ALTER TABLE user_sessions
    ADD COLUMN IF NOT EXISTS device_id UUID REFERENCES devices(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_user_sessions_device_id
    ON user_sessions (device_id);

CREATE TABLE IF NOT EXISTS user_verification_codes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash VARCHAR(255) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    issued_at TIMESTAMPTZ NOT NULL,
    verified_at TIMESTAMPTZ,
    type VARCHAR(32) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_verification_codes_user_type_issued
    ON user_verification_codes (user_id, type, issued_at DESC);
