export type AuthRole = "admin" | "viewer";

export type AuthUser = {
  id: string;
  username: string;
  email: string;
  createdAt: string;
  role: AuthRole;
};

export type AuthSession = {
  accessToken: string;
  user: AuthUser;
};

const AUTH_SESSION_KEY = "zora.auth.session";

function isAuthSession(value: unknown): value is AuthSession {
  if (typeof value !== "object" || value === null) return false;

  const session = value as Partial<AuthSession>;
  return (
    typeof session.accessToken === "string" &&
    typeof session.user === "object" &&
    session.user !== null &&
    typeof session.user.id === "string" &&
    typeof session.user.username === "string" &&
    typeof session.user.email === "string" &&
    typeof session.user.createdAt === "string" &&
    (session.user.role === "admin" || session.user.role === "viewer")
  );
}

export function getAuthSession(): AuthSession | null {
  const storedSession = localStorage.getItem(AUTH_SESSION_KEY);
  if (!storedSession) return null;

  try {
    const parsed: unknown = JSON.parse(storedSession);
    if (isAuthSession(parsed)) {
      const session = { accessToken: parsed.accessToken, user: parsed.user };
      if ("refreshToken" in parsed) saveAuthSession(session);
      return session;
    }
  } catch {
    // Discard malformed session data and require a fresh login.
  }

  localStorage.removeItem(AUTH_SESSION_KEY);
  return null;
}

export function saveAuthSession(session: AuthSession): void {
  localStorage.setItem(AUTH_SESSION_KEY, JSON.stringify({
    accessToken: session.accessToken,
    user: session.user,
  }));
}

export function clearAuthSession(): void {
  localStorage.removeItem(AUTH_SESSION_KEY);
}
