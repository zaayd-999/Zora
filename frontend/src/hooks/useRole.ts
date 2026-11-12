/**
 * useRole — reads the current user role.
 *
 * The project has no auth system yet. This stub reads from VITE_ROLE env var
 * so you can test read-only mode with VITE_ROLE=viewer.
 * When the backend adds auth, replace this hook's body with the real session read.
 */
export type UserRole = 'admin' | 'viewer';

export function useRole(): UserRole {
  const role = import.meta.env.VITE_ROLE as string | undefined;
  return role === 'viewer' ? 'viewer' : 'admin';
}
