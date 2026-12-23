import { targetParams } from '@/graphql/containers';
import { graphqlRequest } from "@/graphql/client";

export type TableColumnInput = {
  name: string;
  dataType: string;
};

export type UserCreationResult = {
  username: string;
  created: boolean;
  sessionAccessGranted: boolean;
  grantedPrivileges: string[];
  failedPrivileges: string[];
  message: string;
};

export type OraclePrincipal = {
  name: string;
  kind: "USER" | "ROLE";
  accountStatus: string | null;
  editable: boolean;
  roles: string[];
  privileges: string[];
  revocablePrivileges: string[];
};

export type OraclePrincipalAction = "LOCK" | "UNLOCK" | "RESET_PASSWORD" | "GRANT_PRIVILEGE" | "REVOKE_PRIVILEGE";

export async function listOraclePrincipals(serverId: string): Promise<OraclePrincipal[]> {
  const data = await graphqlRequest<{ oraclePrincipals: OraclePrincipal[] }>(`
    query OraclePrincipals($serverId: ID!, $container: String) {
      oraclePrincipals(serverId: $serverId, container: $container) {
        name kind accountStatus editable roles privileges revocablePrivileges
      }
    }`, targetParams(serverId));
  return data.oraclePrincipals;
}

export async function editOraclePrincipal(serverId: string, principal: OraclePrincipal,
  action: OraclePrincipalAction, value: string | null, adminPassword: string): Promise<boolean> {
  const data = await graphqlRequest<{ editOraclePrincipal: boolean }>(`
    mutation EditOraclePrincipal($serverId: ID!, $container: String, $kind: OraclePrincipalKind!, $name: String!,
      $action: OraclePrincipalAction!, $value: String, $adminPassword: String!) {
      editOraclePrincipal(serverId: $serverId, container: $container, kind: $kind, name: $name,
        action: $action, value: $value, adminPassword: $adminPassword)
    }`, { ...targetParams(serverId), kind: principal.kind, name: principal.name, action, value, adminPassword });
  return data.editOraclePrincipal;
}

const CREATE_ORACLE_TABLE = /* GraphQL */ `
  mutation CreateOracleTable(
    $serverId: ID!, $container: String
    $tableName: String!
    $columns: [TableColumnInput!]!
    $adminPassword: String!
  ) {
    createOracleTable(
      serverId: $serverId, container: $container
      tableName: $tableName
      columns: $columns
      adminPassword: $adminPassword
    ) {
      tableName
      created
    }
  }
`;

const CREATE_ORACLE_USER = /* GraphQL */ `
  mutation CreateOracleUser(
    $serverId: ID!, $container: String
    $username: String!
    $password: String!
    $adminPassword: String!
    $privileges: [String!]!
  ) {
    createOracleUser(
      serverId: $serverId, container: $container
      username: $username
      password: $password
      adminPassword: $adminPassword
      privileges: $privileges
    ) {
      username
      created
      sessionAccessGranted
      grantedPrivileges
      failedPrivileges
      message
    }
  }
`;

export async function createOracleTable(
  serverId: string,
  tableName: string,
  columns: TableColumnInput[],
  adminPassword: string,
): Promise<{ tableName: string; created: boolean }> {
  const data = await graphqlRequest<{
    createOracleTable: { tableName: string; created: boolean };
  }>(CREATE_ORACLE_TABLE, { ...targetParams(serverId), tableName, columns, adminPassword });

  return data.createOracleTable;
}

export async function createOracleUser(
  serverId: string,
  username: string,
  password: string,
  adminPassword: string,
  privileges: string[],
): Promise<UserCreationResult> {
  const data = await graphqlRequest<{ createOracleUser: UserCreationResult }>(
    CREATE_ORACLE_USER,
    { ...targetParams(serverId), username, password, adminPassword, privileges },
  );

  return data.createOracleUser;
}
