import { getAuthSession } from "@/graphql/authSession";

type GraphQLResponse<T> = {
  data?: T;
  errors?: Array<{ message: string }>;
};

export async function graphqlRequest<T>(
  query: string,
  variables: Record<string, unknown> = {},
): Promise<T> {
  const accessToken = getAuthSession()?.accessToken;
  const response = await fetch("/graphql", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "application/graphql-response+json, application/json",
      ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
    },
    body: JSON.stringify({ query, variables }),
  });

  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`);
  }

  const result: GraphQLResponse<T> = await response.json();

  if (result.errors?.length) {
    if (result.errors.some((error) =>
      (error as { extensions?: { code?: string } }).extensions?.code === "UNAUTHENTICATED"
    )) {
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