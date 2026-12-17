# Database migrations

The backend does not run Flyway automatically (`spring.flyway.enabled=false` in all profiles). Production keeps `baseline-on-migrate=true` and `baseline-version=1` documented for an explicitly enabled, reviewed migration workflow; do not enable automatic migration against Supabase.

## Migration audit and order

- **V1 — baseline schema:** creates `users`, `email_verification_codes`, and their indexes only when absent. This is not a verified, complete snapshot of the live schema, so do not execute V1 against the existing database. Existing installations must be baselined at version 1, which makes Flyway skip V1.
- **V2 — roles and recovery purpose:** assigns `admin` to `zaayd_kaiche`, `viewer` to other rows missing a role, adds the `role` check, and adds `registration` / `password_recovery` purposes to verification codes. It deliberately keeps `users.refresh_token_hash` for V3.
- **V3 — sessions:** creates `user_sessions` if absent, adds the nullable `device_label` and `ip_address` fields if absent, checks an existing table has the remaining columns the application expects, preserves existing session rows, imports non-null legacy refresh hashes, then removes `users.refresh_token_hash`. The imported legacy hashes receive a seven-day session expiration, matching the current session service. Existing revoked rows are not updated or deleted.
- **V4 — server persistence:** creates Oracle and SSH server tables and owner indexes. Used on installations without pre-existing server tables.
- **V6 — server registration alignment:** uses the live Oracle owner and username columns, adds encrypted password storage where missing, and corrects the SSH algorithm constraint where applicable.
- **V7 — cookie sessions and recovery:** adds the `devices` and `user_verification_codes` tables and a nullable `user_sessions.device_id`. Existing users, roles, and session rows are preserved. The new login flow uses device-bound HTTP-only refresh cookies, so existing users need to sign in again.
- **V8 — Oracle server SSH:** adds nullable SSH host, port, username, pinned host fingerprint, and encrypted private key columns to `servers_oracle`. Existing Oracle registrations continue to work. Apply it manually before deploying the SSH form and API. The existing `ZORA_SERVER_CREDENTIAL_KEY` also encrypts SSH private keys; preserve that key and do not put private keys in source control.

V2/V3 do not drop enum/type definitions and add no `NOT NULL` column without first populating existing rows and setting a default. V3 drops the legacy refresh-hash column only after copying it to `user_sessions`.

For the operator procedure and rollback SQL, see [apply-migrations.md](./apply-migrations.md). Never run these migrations through the application against the live database.
