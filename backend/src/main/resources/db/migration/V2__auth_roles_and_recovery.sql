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
