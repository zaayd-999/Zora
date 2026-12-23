# Zora frontend

This is the React, TypeScript, and Vite frontend for Zora. See the [project README](../README.md) for backend setup and database requirements.

## Run locally

1. Start the backend on port `8083`.
2. In this directory, run `npm ci` and then `npm run dev`.
3. Open `http://localhost:5173`.

Vite proxies `/graphql` requests to `http://localhost:8083`. To run the frontend with mock PDB data, set `VITE_USE_MOCK=true` in a local `frontend/.env` file before starting Vite.

## Checks

- `npm run lint` checks the frontend source.
- `npm run build` runs TypeScript checks and creates the production bundle in `dist/`.

`node_modules/`, `dist/`, and local `.env` files are ignored by the repository.
