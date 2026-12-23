export type AuthRole = "admin" | "viewer";

export type AuthUser = {
  id: string;
  username: string;
  email: string;
  createdAt: string;
  role: AuthRole;
};

export type AuthSession = {
  user: AuthUser;
};

// Spring authenticates requests with HttpOnly cookies. Keep only display data in memory.
let session: AuthSession | null = null;

export function getAuthSession() {
  return session;
}

export function saveAuthSession(value: AuthSession) {
  session = value;
}

export function clearAuthSession() {
  session = null;
  localStorage.removeItem("zora.auth.session");
}
