-- Optional SSH access for an Oracle registration. Existing registrations remain valid.
ALTER TABLE public.servers_oracle
    ADD COLUMN IF NOT EXISTS ssh_host varchar(255),
    ADD COLUMN IF NOT EXISTS ssh_port integer,
    ADD COLUMN IF NOT EXISTS ssh_username varchar(255),
    ADD COLUMN IF NOT EXISTS ssh_host_fingerprint varchar(255),
    ADD COLUMN IF NOT EXISTS ssh_private_key_encrypted text;

ALTER TABLE public.servers_oracle DROP CONSTRAINT IF EXISTS chk_servers_oracle_ssh_port;
ALTER TABLE public.servers_oracle ADD CONSTRAINT chk_servers_oracle_ssh_port
    CHECK (ssh_port IS NULL OR ssh_port BETWEEN 1 AND 65535);
