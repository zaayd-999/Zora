import { graphqlRequest } from '@/graphql/client';

export type SchemaTable = {
  name: string;
  numRows: number | null;
  tablespace: string | null;
};

const LIST_TABLES = /* GraphQL */ `
  query ListTables($serverId: ID!) {
    tables(serverId: $serverId) {
      name
      numRows
      tablespace
    }
  }
`;

export async function listTables(serverId: string): Promise<SchemaTable[]> {
  const data = await graphqlRequest<{ tables: SchemaTable[] }>(LIST_TABLES, { serverId });
  return data.tables;
}
