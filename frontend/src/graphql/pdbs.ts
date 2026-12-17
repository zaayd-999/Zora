import { graphqlRequest } from '@/graphql/client';

// ─── Types ────────────────────────────────────────────────────────────────────

export type OpenMode = 'READ_WRITE' | 'READ_ONLY' | 'MOUNTED' | 'MIGRATE';
export type JobStatus = 'RUNNING' | 'DONE' | 'FAILED';
export type PdbActionName = 'CREATE' | 'OPEN_RW' | 'OPEN_RO' | 'CLOSE' | 'SAVE_STATE' | 'DROP';

export type CdbInfo = {
  name: string;
  version: string;
  status: string;
  openMode: string;
  logMode: string;
  role: string;
  charset: string;
  uptimeSeconds: number;
  host: string;
  isCdb: boolean;
};

export type Pdb = {
  name: string;
  conId: number;
  openMode: OpenMode;
  restricted: boolean;
  sizeBytes: number | null;
  createdAt: string | null;
  status: string;
  savedState: string | null;
  activeSessions: number | null;
};

export type Job = {
  id: string;
  status: JobStatus;
  message: string | null;
  errorCode: string | null;
  errorMessage: string | null;
};

export type SqlPreview = { sql: string };

export type OperationLogEntry = {
  id: string;
  timestamp: string;
  user: string;
  action: string;
  target: string;
  status: string;
  errorCode: string | null;
};

export type Datafile = {
  fileName: string;
  tablespaceName: string;
  sizeBytes: number;
  freeBytes: number;
  status: string;
};

export type Service = {
  name: string;
  network: string | null;
  status: string;
};

export type Session = {
  sid: number;
  serial: number;
  username: string | null;
  status: string;
  program: string | null;
  logonTime: string | null;
};

export type PdbActionInput = {
  pdbName: string;
  mode?: OpenMode;
  immediate?: boolean;
  adminUser?: string;
  adminPassword?: string;
  maxSizeBytes?: number;
  openAfterCreate?: boolean;
};

export type CreatePdbInput = {
  name: string;
  adminUser: string;
  adminPassword: string;
  maxSizeBytes?: number;
  openAfterCreate: boolean;
};

// ─── Fragments (inlined – no codegen) ─────────────────────────────────────────

const PDB_FIELDS = /* GraphQL */ `
  fragment PdbFields on Pdb {
    name
    conId
    openMode
    restricted
    sizeBytes
    createdAt
    status
    savedState
    activeSessions
  }
`;

const CDB_FIELDS = /* GraphQL */ `
  fragment CdbFields on CdbInfo {
    name
    version
    status
    openMode
    logMode
    role
    charset
    uptimeSeconds
    host
    isCdb
  }
`;

const JOB_FIELDS = /* GraphQL */ `
  fragment JobFields on Job {
    id
    status
    message
    errorCode
    errorMessage
  }
`;

// ─── Queries ──────────────────────────────────────────────────────────────────

const GET_CDB_INFO = /* GraphQL */ `
  ${CDB_FIELDS}
  query GetCdbInfo($serverId: ID!) {
    cdbInfo(serverId: $serverId) { ...CdbFields }
  }
`;

const GET_PDBS = /* GraphQL */ `
  ${PDB_FIELDS}
  query GetPdbs($serverId: ID!) {
    pdbs(serverId: $serverId) { ...PdbFields }
  }
`;

const GET_PDB = /* GraphQL */ `
  ${PDB_FIELDS}
  query GetPdb($serverId: ID!, $name: String!) {
    pdb(serverId: $serverId, name: $name) { ...PdbFields }
  }
`;

const GET_PDB_DATAFILES = /* GraphQL */ `
  query GetPdbDatafiles($serverId: ID!, $name: String!) {
    pdbDatafiles(serverId: $serverId, name: $name) {
      fileName tablespaceName sizeBytes freeBytes status
    }
  }
`;

const GET_PDB_SERVICES = /* GraphQL */ `
  query GetPdbServices($serverId: ID!, $name: String!) {
    pdbServices(serverId: $serverId, name: $name) { name network status }
  }
`;

const GET_PDB_SESSIONS = /* GraphQL */ `
  query GetPdbSessions($serverId: ID!, $name: String!) {
    pdbSessions(serverId: $serverId, name: $name) { sid serial username status program logonTime }
  }
`;

const GET_SQL_PREVIEW = /* GraphQL */ `
  query GetSqlPreview($action: PdbAction!, $input: PdbActionInput!) {
    sqlPreview(action: $action, input: $input) { sql }
  }
`;

const GET_JOB = /* GraphQL */ `
  ${JOB_FIELDS}
  query GetJob($id: ID!) {
    job(id: $id) { ...JobFields }
  }
`;

const GET_OPERATION_LOG = /* GraphQL */ `
  query GetOperationLog($serverId: ID!, $limit: Int) {
    operationLog(serverId: $serverId, limit: $limit) {
      id timestamp user action target status errorCode
    }
  }
`;

// ─── Mutations ────────────────────────────────────────────────────────────────

const OPEN_PDB = /* GraphQL */ `
  ${JOB_FIELDS}
  mutation OpenPdb($serverId: ID!, $name: String!, $mode: OpenMode!) {
    openPdb(serverId: $serverId, name: $name, mode: $mode) { ...JobFields }
  }
`;

const CLOSE_PDB = /* GraphQL */ `
  ${JOB_FIELDS}
  mutation ClosePdb($serverId: ID!, $name: String!, $immediate: Boolean) {
    closePdb(serverId: $serverId, name: $name, immediate: $immediate) { ...JobFields }
  }
`;

const SAVE_PDB_STATE = /* GraphQL */ `
  ${JOB_FIELDS}
  mutation SavePdbState($serverId: ID!, $name: String!) {
    savePdbState(serverId: $serverId, name: $name) { ...JobFields }
  }
`;

const CREATE_PDB = /* GraphQL */ `
  ${JOB_FIELDS}
  mutation CreatePdb($serverId: ID!, $input: CreatePdbInput!) {
    createPdb(serverId: $serverId, input: $input) { ...JobFields }
  }
`;

const DROP_PDB = /* GraphQL */ `
  ${JOB_FIELDS}
  mutation DropPdb($serverId: ID!, $name: String!, $includingDatafiles: Boolean!) {
    dropPdb(serverId: $serverId, name: $name, includingDatafiles: $includingDatafiles) { ...JobFields }
  }
`;

// ─── Query functions ──────────────────────────────────────────────────────────

export async function getCdbInfo(serverId: string): Promise<CdbInfo | null> {
  const data = await graphqlRequest<{ cdbInfo: CdbInfo | null }>(GET_CDB_INFO, {serverId});
  return data.cdbInfo;
}

export async function getPdbs(serverId: string): Promise<Pdb[]> {
  const data = await graphqlRequest<{ pdbs: Pdb[] }>(GET_PDBS, {serverId});
  return data.pdbs;
}

export async function getPdb(name: string, serverId: string): Promise<Pdb | null> {
  const data = await graphqlRequest<{ pdb: Pdb | null }>(GET_PDB, { serverId, name });
  return data.pdb;
}

export async function getPdbDatafiles(name: string, serverId: string): Promise<Datafile[]> {
  const data = await graphqlRequest<{ pdbDatafiles: Datafile[] }>(GET_PDB_DATAFILES, { serverId, name });
  return data.pdbDatafiles;
}

export async function getPdbServices(name: string, serverId: string): Promise<Service[]> {
  const data = await graphqlRequest<{ pdbServices: Service[] }>(GET_PDB_SERVICES, { serverId, name });
  return data.pdbServices;
}

export async function getPdbSessions(name: string, serverId: string): Promise<Session[]> {
  const data = await graphqlRequest<{ pdbSessions: Session[] }>(GET_PDB_SESSIONS, { serverId, name });
  return data.pdbSessions;
}

export async function getSqlPreview(
  action: string,
  input: PdbActionInput,
): Promise<string> {
  const data = await graphqlRequest<{ sqlPreview: SqlPreview }>(GET_SQL_PREVIEW, { action, input });
  return data.sqlPreview.sql;
}

export async function getJob(id: string): Promise<Job> {
  const data = await graphqlRequest<{ job: Job }>(GET_JOB, { id });
  return data.job;
}

export async function getOperationLog(limit: number, serverId: string): Promise<OperationLogEntry[]> {
  const data = await graphqlRequest<{ operationLog: OperationLogEntry[] }>(GET_OPERATION_LOG, { serverId, limit });
  return data.operationLog;
}

// ─── Mutation functions ───────────────────────────────────────────────────────

export async function openPdb(name: string, mode: OpenMode, serverId: string): Promise<Job> {
  const data = await graphqlRequest<{ openPdb: Job }>(OPEN_PDB, { serverId, name, mode });
  return data.openPdb;
}

export async function closePdb(name: string, immediate: boolean, serverId: string): Promise<Job> {
  const data = await graphqlRequest<{ closePdb: Job }>(CLOSE_PDB, { serverId, name, immediate });
  return data.closePdb;
}

export async function savePdbState(name: string, serverId: string): Promise<Job> {
  const data = await graphqlRequest<{ savePdbState: Job }>(SAVE_PDB_STATE, { serverId, name });
  return data.savePdbState;
}

export async function createPdb(input: CreatePdbInput, serverId: string): Promise<Job> {
  const data = await graphqlRequest<{ createPdb: Job }>(CREATE_PDB, { serverId, input });
  return data.createPdb;
}

export async function dropPdb(name: string, includingDatafiles: boolean, serverId: string): Promise<Job> {
  const data = await graphqlRequest<{ dropPdb: Job }>(DROP_PDB, { serverId, name, includingDatafiles });
  return data.dropPdb;
}
