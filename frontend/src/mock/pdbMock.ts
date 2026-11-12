/**
 * In-process mock for the PDB GraphQL API.
 * Activated when VITE_USE_MOCK=true in the environment.
 *
 * Strategy: monkey-patch globalThis.fetch so that POST /graphql requests
 * are intercepted and answered from mock data. All other requests are passed
 * through unchanged. This keeps the mock entirely inside the existing
 * raw-fetch client without adding new dependencies.
 *
 * Usage: import '@/mock/pdbMock' in main.tsx when VITE_USE_MOCK is set.
 */

import type { CdbInfo, Pdb, Job, OperationLogEntry, Datafile, Service, Session } from '@/graphql/pdbs';

// ─── Mock data ────────────────────────────────────────────────────────────────

let mockPdbs: Pdb[] = [
  {
    name: 'CDB$ROOT',
    conId: 1,
    openMode: 'READ_WRITE',
    restricted: false,
    sizeBytes: null,
    createdAt: '2023-01-15T08:00:00Z',
    status: 'NORMAL',
    savedState: null,
    activeSessions: 4,
  },
  {
    name: 'PDB$SEED',
    conId: 2,
    openMode: 'READ_ONLY',
    restricted: false,
    sizeBytes: 1_073_741_824,
    createdAt: '2023-01-15T08:00:00Z',
    status: 'NORMAL',
    savedState: null,
    activeSessions: 0,
  },
  {
    name: 'HRPDB',
    conId: 3,
    openMode: 'READ_WRITE',
    restricted: false,
    sizeBytes: 5_368_709_120,
    createdAt: '2024-03-10T10:30:00Z',
    status: 'NORMAL',
    savedState: 'OPEN',
    activeSessions: 12,
  },
  {
    name: 'FINPDB',
    conId: 4,
    openMode: 'MOUNTED',
    restricted: false,
    sizeBytes: 10_737_418_240,
    createdAt: '2024-02-20T09:15:00Z',
    status: 'NORMAL',
    savedState: 'CLOSE',
    activeSessions: 0,
  },
  {
    name: 'DEVPDB',
    conId: 5,
    openMode: 'READ_ONLY',
    restricted: true,
    sizeBytes: 2_147_483_648,
    createdAt: '2025-06-01T12:00:00Z',
    status: 'RESTRICTED',
    savedState: null,
    activeSessions: 2,
  },
  {
    name: 'REPORTPDB',
    conId: 6,
    openMode: 'READ_WRITE',
    restricted: false,
    sizeBytes: 7_516_192_768,
    createdAt: '2025-01-08T14:45:00Z',
    status: 'NORMAL',
    savedState: 'OPEN',
    activeSessions: 0,
  },
];

const mockCdbInfo: CdbInfo = {
  name: 'ORCL',
  version: '19.3.0.0.0',
  status: 'OPEN',
  openMode: 'READ_WRITE',
  logMode: 'ARCHIVELOG',
  role: 'PRIMARY',
  charset: 'AL32UTF8',
  uptimeSeconds: 345_600,
  host: 'db-host-01.example.com',
  isCdb: true,
};

// Set isCdb = false in the mock below to test the non-CDB banner:
export const mockCdbInfoNonCdb: CdbInfo = { ...mockCdbInfo, isCdb: false, name: 'ORCL_NONCDB' };

const mockJobStore = new Map<string, Job>();
let jobSeq = 1;

const mockOperationLog: OperationLogEntry[] = [
  {
    id: 'log-1',
    timestamp: new Date(Date.now() - 120_000).toISOString(),
    user: 'SYS',
    action: 'OPEN',
    target: 'HRPDB',
    status: 'SUCCESS',
    errorCode: null,
  },
  {
    id: 'log-2',
    timestamp: new Date(Date.now() - 60_000).toISOString(),
    user: 'SYS',
    action: 'CLOSE',
    target: 'FINPDB',
    status: 'SUCCESS',
    errorCode: null,
  },
  {
    id: 'log-3',
    timestamp: new Date(Date.now() - 30_000).toISOString(),
    user: 'SYS',
    action: 'OPEN',
    target: 'DEVPDB',
    status: 'FAILED',
    errorCode: 'ORA-65020',
  },
];

const mockDatafiles: Datafile[] = [
  { fileName: '/u01/app/oracle/oradata/ORCL/system01.dbf', tablespaceName: 'SYSTEM', sizeBytes: 1_073_741_824, freeBytes: 214_748_365, status: 'ONLINE' },
  { fileName: '/u01/app/oracle/oradata/ORCL/sysaux01.dbf', tablespaceName: 'SYSAUX', sizeBytes: 536_870_912, freeBytes: 107_374_182, status: 'ONLINE' },
  { fileName: '/u01/app/oracle/oradata/ORCL/users01.dbf', tablespaceName: 'USERS', sizeBytes: 268_435_456, freeBytes: 120_000_000, status: 'ONLINE' },
];

const mockServices: Service[] = [
  { name: 'HRPDB', network: 'HRPDB.example.com', status: 'ACTIVE' },
  { name: 'HRPDB_RO', network: null, status: 'INACTIVE' },
];

const mockSessions: Session[] = [
  { sid: 11, serial: 1203, username: 'HR', status: 'ACTIVE', program: 'sqlplus.exe', logonTime: new Date(Date.now() - 3600_000).toISOString() },
  { sid: 24, serial: 876, username: 'APP_USER', status: 'INACTIVE', program: 'JDBC Thin Client', logonTime: new Date(Date.now() - 600_000).toISOString() },
  { sid: 38, serial: 45, username: 'REPORTS', status: 'ACTIVE', program: 'python3.12', logonTime: new Date(Date.now() - 900_000).toISOString() },
];

// ─── Helpers ──────────────────────────────────────────────────────────────────

function delay(ms: number) {
  return new Promise<void>((res) => setTimeout(res, ms));
}

function gqlOk<T>(data: T): Response {
  return new Response(JSON.stringify({ data }), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  });
}

function gqlError(message: string, code?: string): Response {
  const error: Record<string, unknown> = { message };
  if (code) error.extensions = { code };
  return new Response(JSON.stringify({ errors: [error] }), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  });
}

function startJob(applyFn: () => void, shouldFail = false): Job {
  const id = `job-${jobSeq++}`;
  const job: Job = { id, status: 'RUNNING', message: null, errorCode: null, errorMessage: null };
  mockJobStore.set(id, { ...job });

  setTimeout(() => {
    if (shouldFail) {
      mockJobStore.set(id, {
        id,
        status: 'FAILED',
        message: 'ORA-65020: pluggable database DEVPDB is already closed',
        errorCode: 'ORA-65020',
        errorMessage: 'Pluggable database is already closed.',
      });
    } else {
      applyFn();
      mockJobStore.set(id, { id, status: 'DONE', message: 'Operation completed.', errorCode: null, errorMessage: null });
    }
  }, 6_000);

  return { ...job };
}

// ─── Query handlers ───────────────────────────────────────────────────────────

function handleQuery(operationName: string, variables: Record<string, unknown>): Response | null {
  switch (operationName) {
    case 'GetCdbInfo':
      // Flip to mockCdbInfoNonCdb to test non-CDB banner
      return gqlOk({ cdbInfo: mockCdbInfo });

    case 'GetPdbs':
      return gqlOk({ pdbs: mockPdbs });

    case 'GetPdb': {
      const pdb = mockPdbs.find((p) => p.name === variables.name) ?? null;
      return gqlOk({ pdb });
    }

    case 'GetPdbDatafiles':
      return gqlOk({ pdbDatafiles: mockDatafiles });

    case 'GetPdbServices':
      return gqlOk({ pdbServices: mockServices });

    case 'GetPdbSessions':
      return gqlOk({ pdbSessions: mockSessions });

    case 'GetSqlPreview': {
      const action = variables.action as string;
      const input = variables.input as Record<string, unknown>;
      const pdbName = input.pdbName as string ?? 'PDB';
      const sqlMap: Record<string, string> = {
        OPEN_RW:   `ALTER PLUGGABLE DATABASE ${pdbName} OPEN READ WRITE;`,
        OPEN_RO:   `ALTER PLUGGABLE DATABASE ${pdbName} OPEN READ ONLY;`,
        CLOSE:     `ALTER PLUGGABLE DATABASE ${pdbName} CLOSE IMMEDIATE;`,
        SAVE_STATE:`ALTER PLUGGABLE DATABASE ${pdbName} SAVE STATE;`,
        CREATE:    `CREATE PLUGGABLE DATABASE ${pdbName}\n  ADMIN USER ${(input.adminUser as string) ?? 'ADMIN'} IDENTIFIED BY ***\n  FILE_NAME_CONVERT = ('pdbseed', '${pdbName.toLowerCase()}');`,
        DROP:      `DROP PLUGGABLE DATABASE ${pdbName} INCLUDING DATAFILES;`,
      };
      return gqlOk({ sqlPreview: { sql: sqlMap[action] ?? `-- ${action} ${pdbName}` } });
    }

    case 'GetJob': {
      const id = variables.id as string;
      const job = mockJobStore.get(id);
      if (!job) return gqlError('Job not found');
      return gqlOk({ job });
    }

    case 'GetOperationLog':
      return gqlOk({ operationLog: [...mockOperationLog].reverse() });

    default:
      return null;
  }
}

// ─── Mutation handlers ────────────────────────────────────────────────────────

function handleMutation(operationName: string, variables: Record<string, unknown>): Response | null {
  switch (operationName) {
    case 'OpenPdb': {
      const name = variables.name as string;
      const mode = variables.mode as Pdb['openMode'];
      const job = startJob(() => {
        mockPdbs = mockPdbs.map((p) =>
          p.name === name ? { ...p, openMode: mode, status: 'NORMAL', activeSessions: 0 } : p,
        );
        mockOperationLog.push({ id: `log-${Date.now()}`, timestamp: new Date().toISOString(), user: 'SYS', action: 'OPEN', target: name, status: 'SUCCESS', errorCode: null });
      });
      return gqlOk({ openPdb: job });
    }

    case 'ClosePdb': {
      const name = variables.name as string;
      // Simulate DEVPDB always failing with ORA-65020
      const fail = name === 'DEVPDB';
      const job = startJob(() => {
        mockPdbs = mockPdbs.map((p) =>
          p.name === name ? { ...p, openMode: 'MOUNTED', status: 'NORMAL', activeSessions: 0 } : p,
        );
        mockOperationLog.push({ id: `log-${Date.now()}`, timestamp: new Date().toISOString(), user: 'SYS', action: 'CLOSE', target: name, status: 'SUCCESS', errorCode: null });
      }, fail);
      return gqlOk({ closePdb: job });
    }

    case 'SavePdbState': {
      const name = variables.name as string;
      const job = startJob(() => {
        const pdb = mockPdbs.find((p) => p.name === name);
        if (pdb) {
          mockPdbs = mockPdbs.map((p) =>
            p.name === name ? { ...p, savedState: p.openMode === 'MOUNTED' ? 'CLOSE' : 'OPEN' } : p,
          );
        }
        mockOperationLog.push({ id: `log-${Date.now()}`, timestamp: new Date().toISOString(), user: 'SYS', action: 'SAVE_STATE', target: name, status: 'SUCCESS', errorCode: null });
      });
      return gqlOk({ savePdbState: job });
    }

    case 'CreatePdb': {
      const input = variables.input as { name: string; adminUser: string; openAfterCreate: boolean; maxSizeBytes?: number };
      const job = startJob(() => {
        const newPdb: Pdb = {
          name: input.name.toUpperCase(),
          conId: mockPdbs.length + 1,
          openMode: input.openAfterCreate ? 'READ_WRITE' : 'MOUNTED',
          restricted: false,
          sizeBytes: input.maxSizeBytes ?? 2_147_483_648,
          createdAt: new Date().toISOString(),
          status: 'NORMAL',
          savedState: null,
          activeSessions: 0,
        };
        mockPdbs = [...mockPdbs, newPdb];
        mockOperationLog.push({ id: `log-${Date.now()}`, timestamp: new Date().toISOString(), user: 'SYS', action: 'CREATE', target: input.name, status: 'SUCCESS', errorCode: null });
      });
      return gqlOk({ createPdb: job });
    }

    case 'DropPdb': {
      const name = variables.name as string;
      const job = startJob(() => {
        mockPdbs = mockPdbs.filter((p) => p.name !== name);
        mockOperationLog.push({ id: `log-${Date.now()}`, timestamp: new Date().toISOString(), user: 'SYS', action: 'DROP', target: name, status: 'SUCCESS', errorCode: null });
      });
      return gqlOk({ dropPdb: job });
    }

    default:
      return null;
  }
}

// ─── Fetch interceptor ────────────────────────────────────────────────────────

const originalFetch = globalThis.fetch;

export function installMock() {
  globalThis.fetch = async (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
    const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;

    if (!url.endsWith('/graphql') && !url.includes('/graphql?')) {
      return originalFetch(input, init);
    }

    const body = JSON.parse((init?.body as string) ?? '{}') as {
      query?: string;
      operationName?: string;
      variables?: Record<string, unknown>;
    };

    const variables = body.variables ?? {};

    // Derive operation name from operationName field or parse from query string
    let operationName = body.operationName ?? '';
    if (!operationName && body.query) {
      const match = /(?:query|mutation)\s+(\w+)/.exec(body.query);
      operationName = match?.[1] ?? '';
    }

    const isMutation = body.query?.trimStart().startsWith('mutation') ?? false;

    // Simulate network latency
    await delay(isMutation ? 300 : 180);

    const response = isMutation
      ? handleMutation(operationName, variables)
      : handleQuery(operationName, variables);

    if (response) return response;

    // Fall through to real network for unhandled operations
    return originalFetch(input, init);
  };
}
