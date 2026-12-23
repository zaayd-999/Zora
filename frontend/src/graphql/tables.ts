import { targetParams } from '@/graphql/containers';
import { graphqlRequest } from '@/graphql/client';

export type SchemaTable = {
  name: string;
  numRows: number | null;
  tablespace: string | null;
};

const LIST_TABLES = /* GraphQL */ `
  query ListTables($serverId: ID!, $container: String) {
    tables(serverId: $serverId, container: $container) {
      name
      numRows
      tablespace
    }
  }
`;

export async function listTables(serverId: string): Promise<SchemaTable[]> {
  const data = await graphqlRequest<{ tables: SchemaTable[] }>(LIST_TABLES, targetParams(serverId));
  return data.tables;
}
