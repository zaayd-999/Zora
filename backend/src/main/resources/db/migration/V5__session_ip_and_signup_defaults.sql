-- Corrective migration for databases where V2 and V3 have already been applied.
-- V3 created user_sessions.ip_address as INET, but the application binds a String.
-- varchar(45) is wide enough for the longest textual IPv6 address.
ALTER TABLE user_sessions
    ALTER COLUMN ip_address TYPE VARCHAR(45) USING ip_address::text;

-- Spring Data JDBC omits a null UUID id from INSERT and expects the database to
-- generate it. Fresh databases built only from V1/V3 had no default here, so
-- every session insert failed with a null primary key.
ALTER TABLE user_sessions
    ALTER COLUMN id SET DEFAULT gen_random_uuid();

ALTER TABLE users
    ALTER COLUMN id SET DEFAULT gen_random_uuid();

ALTER TABLE user_sessions
    ALTER COLUMN ip_address DROP NOT NULL;

-- Re-assert the safe defaults from V2. These defaults protect rows created
-- outside the application, while the application also sets both values
-- explicitly so Spring Data JDBC never inserts an explicit NULL.
ALTER TABLE users
    ALTER COLUMN role SET DEFAULT 'viewer';

ALTER TABLE email_verification_codes
    ALTER COLUMN purpose SET DEFAULT 'registration';
