# Database migrations

Migrations are delivered as Flyway SQL files under `backend/src/main/resources/db/migration`.
The production profile has `spring.flyway.enabled=true`, `baseline-on-migrate=true`, and a baseline version of `0`.
Normal tests and development runs do not execute migrations.

Apply them yourself only after reviewing the SQL and backing up the database.

## Order

1. `V1__baseline_existing_schema.sql` establishes the existing `users` and `email_verification_codes` shape.
2. `V2__auth_roles_and_recovery.sql` adds `admin`/`viewer` roles, removes `users.refresh_token_hash`, and adds `registration`/`password_recovery` verification purposes.
3. `V3__user_sessions.sql` adds multi-device refresh sessions in `user_sessions`.
4. `V4__persist_servers.sql` adds Oracle and SSH server persistence tables.
