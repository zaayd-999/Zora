import { graphqlRequest } from "@/graphql/client";

export type Server = {
  id: string;
  sshServerId: string | null;
  name: string;
  host: string;
  port: number;
  serviceName: string;
  oracleSid: string | null;
  oracleHome: string | null;
  username: string | null;
  status: string;
  createdAt: string;
  verifiedAt: string | null;
};

export type ServerInput = {
  name: string;
  host: string;
  port: number;
  serviceName: string;
  oracleSid: string;
  oracleHome: string;
  username: string;
  password: string;
  sshServerId: string | null;
};

const fields = `
  id sshServerId name host port serviceName oracleSid oracleHome
  username status createdAt verifiedAt
`;

export async function listServers() {
  const data = await graphqlRequest<{ oracleServers: Server[] }>(
    `query OracleServers { oracleServers { ${fields} } }`,
  );
  return data.oracleServers;
}

export async function getServer(id: string) {
  const data = await graphqlRequest<{ oracleServer: Server }>(
    `query OracleServer($id: ID!) { oracleServer(id: $id) { ${fields} } }`, { id },
  );
  return data.oracleServer;
}

export async function addServer(input: ServerInput) {
  const data = await graphqlRequest<{ registerOracleServer: Server }>(
    `mutation RegisterOracleServer($input: OracleRegistrationInput!) {
      registerOracleServer(input: $input) { ${fields} }
    }`, { input },
  );
  return data.registerOracleServer;
}

export async function verifyServer(id: string) {
  const data = await graphqlRequest<{ verifyOracleServer: Server }>(
    `mutation VerifyOracleServer($id: ID!) { verifyOracleServer(id: $id) { ${fields} } }`, { id },
  );
  return data.verifyOracleServer;
}

export async function removeServer(id: string) {
  const data = await graphqlRequest<{ deleteOracleServer: boolean }>(
    `mutation DeleteOracleServer($id: ID!) { deleteOracleServer(id: $id) }`, { id },
  );
  if (!data.deleteOracleServer) throw new Error("Server could not be deleted.");
  return data.deleteOracleServer;
}
