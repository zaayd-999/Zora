type GraphQLResponse<T> = {
  data?: T;
  errors?: Array<{ message: string; extensions?: { code?: string } }>;
};

function expireSession(): never {
  window.dispatchEvent(new Event("zora:expired"));
  throw new Error("UNAUTHENTICATED");
}

export async function graphqlRequest<T>(
  query: string,
  variables: Record<string, unknown> = {},
): Promise<T> {
  const response = await fetch("/graphql", {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ query, variables }),
  });

  if (response.status === 401) expireSession();
  if (!response.ok) throw new Error(`GraphQL request failed (${response.status})`);

  const result: GraphQLResponse<T> = await response.json();
  if (result.errors?.some(error => error.extensions?.code === "UNAUTHENTICATED")) {
    expireSession();
  }
  if (result.errors?.length) {
    throw new Error(result.errors.map(error => error.message).join(", "));
  }
  if (result.data == null) throw new Error("The backend returned no data");
  return result.data;
}
