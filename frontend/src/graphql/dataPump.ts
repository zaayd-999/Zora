import { graphqlRequest } from '@/graphql/client';

export type DataPumpDirectory = {
  directoryName: string;
  directoryPath: string;
  owner: string;
};

export type DataPumpJob = {
  jobId: string;
  jobName: string;
  operation: string;
  state: string;
  jobMode: string;
  owner: string | null;
  startTime: string | null;
  endTime: string | null;
  errorMessage: string | null;
};

export type DataPumpJobStatus = {
  jobName: string;
  state: string;
  progressPercent: number | null;
  bytesProcessed: number | null;
  errors: string[];
};

export type DataPumpExportInput = {
  jobName: string;
  mode: string;
  schemas?: string[];
  tables?: string[];
  dumpFileName: string;
  logFileName: string;
  directoryName: string;
  parallelism?: number;
};

export type SchemaRemapInput = { from: string; to: string };

export type DataPumpImportInput = {
  jobName: string;
  dumpFileName: string;
  directoryName: string;
  schemas?: string[];
  remapSchema?: SchemaRemapInput[];
  logFileName: string;
  parallelism?: number;
};

const DIRECTORY_FIELDS = /* GraphQL */ `
  directoryName
  directoryPath
  owner
`;

const JOB_FIELDS = /* GraphQL */ `
  jobId
  jobName
  operation
  state
  jobMode
  owner
  startTime
  endTime
  errorMessage
`;

const LIST_DIRECTORIES = /* GraphQL */ `
  query DataPumpDirectories {
    dataPumpDirectories { ${DIRECTORY_FIELDS} }
  }
`;

const LIST_JOBS = /* GraphQL */ `
  query DataPumpJobs {
    dataPumpJobs { ${JOB_FIELDS} }
  }
`;

const EXPORT_PREVIEW = /* GraphQL */ `
  query ExportPreview($input: DataPumpExportInput!) {
    exportPreview(input: $input) { sql }
  }
`;

const IMPORT_PREVIEW = /* GraphQL */ `
  query ImportPreview($input: DataPumpImportInput!) {
    importPreview(input: $input) { sql }
  }
`;

const CREATE_DIRECTORY = /* GraphQL */ `
  mutation CreateDataPumpDirectory($name: String!, $path: String!) {
    createDataPumpDirectory(name: $name, path: $path) { ${DIRECTORY_FIELDS} }
  }
`;

const DROP_DIRECTORY = /* GraphQL */ `
  mutation DropDataPumpDirectory($name: String!) {
    dropDataPumpDirectory(name: $name)
  }
`;

const START_EXPORT = /* GraphQL */ `
  mutation StartExport($input: DataPumpExportInput!) {
    startExport(input: $input) { ${JOB_FIELDS} }
  }
`;

const START_IMPORT = /* GraphQL */ `
  mutation StartImport($input: DataPumpImportInput!) {
    startImport(input: $input) { ${JOB_FIELDS} }
  }
`;

const STOP_JOB = /* GraphQL */ `
  mutation StopDataPumpJob($jobName: String!) {
    stopDataPumpJob(jobName: $jobName)
  }
`;

const GET_JOB_STATUS = /* GraphQL */ `
  query DataPumpJobStatus($jobName: String!) {
    dataPumpJobStatus(jobName: $jobName) {
      jobName
      state
      progressPercent
      bytesProcessed
      errors
    }
  }
`;

export async function listDataPumpDirectories(): Promise<DataPumpDirectory[]> {
  const data = await graphqlRequest<{ dataPumpDirectories: DataPumpDirectory[] }>(LIST_DIRECTORIES);
  return data.dataPumpDirectories;
}

export async function listDataPumpJobs(): Promise<DataPumpJob[]> {
  const data = await graphqlRequest<{ dataPumpJobs: DataPumpJob[] }>(LIST_JOBS);
  return data.dataPumpJobs;
}

export async function previewDataPumpExport(input: DataPumpExportInput): Promise<string> {
  const data = await graphqlRequest<{ exportPreview: { sql: string } }>(EXPORT_PREVIEW, { input });
  return data.exportPreview.sql;
}

export async function previewDataPumpImport(input: DataPumpImportInput): Promise<string> {
  const data = await graphqlRequest<{ importPreview: { sql: string } }>(IMPORT_PREVIEW, { input });
  return data.importPreview.sql;
}

export async function createDataPumpDirectory(
  name: string,
  path: string,
): Promise<DataPumpDirectory> {
  const data = await graphqlRequest<{ createDataPumpDirectory: DataPumpDirectory }>(
    CREATE_DIRECTORY,
    { name, path },
  );
  return data.createDataPumpDirectory;
}

export async function dropDataPumpDirectory(name: string): Promise<boolean> {
  const data = await graphqlRequest<{ dropDataPumpDirectory: boolean }>(DROP_DIRECTORY, { name });
  return data.dropDataPumpDirectory;
}

export async function startDataPumpExport(input: DataPumpExportInput): Promise<DataPumpJob> {
  const data = await graphqlRequest<{ startExport: DataPumpJob }>(START_EXPORT, { input });
  return data.startExport;
}

export async function startDataPumpImport(input: DataPumpImportInput): Promise<DataPumpJob> {
  const data = await graphqlRequest<{ startImport: DataPumpJob }>(START_IMPORT, { input });
  return data.startImport;
}

export async function stopDataPumpJob(jobName: string): Promise<boolean> {
  const data = await graphqlRequest<{ stopDataPumpJob: boolean }>(STOP_JOB, { jobName });
  return data.stopDataPumpJob;
}

export async function getDataPumpJobStatus(jobName: string): Promise<DataPumpJobStatus | null> {
  const data = await graphqlRequest<{ dataPumpJobStatus: DataPumpJobStatus | null }>(
    GET_JOB_STATUS,
    { jobName },
  );
  return data.dataPumpJobStatus;
}