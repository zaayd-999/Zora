# Zora

Zora is a Java/Spring Boot and React application for managing Oracle databases and PostgreSQL-backed user sessions.

## Run

1. Configure `backend/.env` or environment variables from `.env.example`.
2. Start the backend from `backend/`: `./mvnw spring-boot:run`.
3. The backend listens on port `8083`.
4. Start the frontend from `frontend/`: `npm install && npm run dev`.
5. Vite serves port `5173` and proxies `/graphql` to `http://localhost:8083`.

## Oracle server registrations

The backend stores each signed-in user's Oracle registrations in PostgreSQL. The Servers page requires the V6 server-registration schema, and the merged authentication flow requires V7. Follow the procedure in [docs/apply-migrations.md](docs/apply-migrations.md).

Set `ZORA_SERVER_CREDENTIAL_KEY` to a Base64-encoded, cryptographically random 32-byte key in the backend environment or private `backend/.env`. Generate it once per deployment and retain it across restarts and replicas. Back it up separately from the database. Restoring saved Oracle passwords requires both the database and this key. Leaving the password blank when editing a registration preserves its saved password.

To generate a key for a new deployment, run `python -c "import base64, secrets; print(base64.b64encode(secrets.token_bytes(32)).decode())"` and save the output privately.

## Architecture

- React/Vite frontend
- Spring GraphQL backend
- PostgreSQL/Supabase auth and session persistence
- Oracle JDBC connections for PDB and Data Pump operations

## Database migrations

Apply reviewed Flyway migrations under `backend/src/main/resources/db/migration` yourself. See `docs/migrations.md`.

## Supabase bypass role

The backend uses the configured database bypass/service role so Supabase RLS is not applied to backend queries. No RLS policies are added or changed.
