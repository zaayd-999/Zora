-- Keep existing UUIDs, ownership, indexes and encrypted credentials on V4 installations.
DO $migration$
BEGIN
    IF EXISTS (SELECT FROM information_schema.columns WHERE table_schema = 'public'
               AND table_name = 'servers_oracle' AND column_name = 'owner_user_id') THEN
        ALTER TABLE public.servers_oracle RENAME COLUMN owner_user_id TO user_id;
    END IF;
    IF EXISTS (SELECT FROM information_schema.columns WHERE table_schema = 'public'
               AND table_name = 'servers_oracle' AND column_name = 'username') THEN
        ALTER TABLE public.servers_oracle RENAME COLUMN username TO oracle_username;
    END IF;
END
$migration$;

ALTER TABLE public.servers_oracle ADD COLUMN IF NOT EXISTS password_encrypted text;

-- The live enum already enforces ed25519/rsa. Replace the incompatible uppercase check.
DO $migration$
BEGIN
    IF EXISTS (SELECT FROM information_schema.columns WHERE table_schema = 'public'
               AND table_name = 'servers_ssh' AND column_name = 'key_algorithm') THEN
        ALTER TABLE public.servers_ssh DROP CONSTRAINT IF EXISTS chk_ssh_key_algorithm;
        ALTER TABLE public.servers_ssh ADD CONSTRAINT chk_ssh_key_algorithm
            CHECK (key_algorithm::text IN ('ed25519', 'rsa'));
    END IF;
END
$migration$;
