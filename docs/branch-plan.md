# Proposed default branch plan

## Proposed default branch

Use `main` as the proposed Zora default branch after repository-side review. Keep `backup-master-before-sync` as an archived backup.

## Archive

Archive obsolete migration/status reports and legacy root documentation under `docs/archive/`.

## Origin master recovery work remaining

The retained origin/master recovery work is the password-recovery email template and the `requestPasswordReset` / `resetPassword` mutations. The legacy envelope-based recovery API was not adopted; the HEAD AuthPayload shape remains unchanged.
