import {
  clearAuthSession,
  getAuthSession,
  saveAuthSession,
  type AuthSession,
} from "@/graphql/authSession";

type GraphQLResponse<T> = {
  data?: T;
  errors?: Array<{ message: string }>;
};

let refreshInFlight: Promise<AuthSession | null> | null = null;

async function refreshSession(refreshToken: string): Promise<AuthSession | null> {
  if (refreshInFlight) return refreshInFlight;

  refreshInFlight = (async () => {
    try {
      const response = await fetch("/graphql", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/graphql-response+json, application/json",
          Authorization: `Bearer ${refreshToken}`,
        },
        body: JSON.stringify({
          query: `
            mutation RefreshToken($refreshToken: String!) {
              refreshToken(refreshToken: $refreshToken) {
                accessToken
                refreshToken
                user {
                  id
                  username
                  email
                  createdAt
                  role
                }
              }
            }
          `,
          variables: { refreshToken },
        }),
      });

      if (!response.ok) return null;
      const result = await response.json() as GraphQLResponse<{ refreshToken: AuthSession }>;
      if (result.errors?.length || !result.data?.refreshToken) return null;

      saveAuthSession(result.data.refreshToken);
      return result.data.refreshToken;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

export async function graphqlRequest<T>(
  query: string,
  variables: Record<string, unknown> = {},
  authorizationToken?: string,
): Promise<T> {
  const session = getAuthSession();
  const token = authorizationToken ?? session?.accessToken;

  const performRequest = async (bearerToken?: string) => fetch("/graphql", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "application/graphql-response+json, application/json",
      ...(bearerToken ? { Authorization: `Bearer ${bearerToken}` } : {}),
    },
    body: JSON.stringify({ query, variables }),
  });

  let response = await performRequest(token);

  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`);
  }

  const result: GraphQLResponse<T> = await response.json();

  if (result.errors?.length) {
    const unauthenticated = result.errors.some((error) =>
      (error as { extensions?: { code?: string } }).extensions?.code === "UNAUTHENTICATED"
    );
    if (unauthenticated && !authorizationToken && session?.refreshToken) {
      const refreshedSession = await refreshSession(session.refreshToken);
      if (refreshedSession) {
        response = await performRequest(refreshedSession.accessToken);
        if (!response.ok) {
          throw new Error(`Request failed (${response.status})`);
        }
        const retryResult: GraphQLResponse<T> = await response.json();
        if (retryResult.errors?.length) {
          throw new Error(
            retryResult.errors.map((error) => error.message).join(", "),
          );
        }
        if (retryResult.data === undefined) {
          throw new Error("The backend returned no data");
        }
        return retryResult.data;
      }
      clearAuthSession();
    }
    if (unauthenticated) {
      throw new Error("UNAUTHENTICATED");
    }
    throw new Error(
      result.errors.map((error) => error.message).join(", "),
    );
  }

  if (result.data === undefined) {
    throw new Error("The backend returned no data");
  }

  return result.data;
}