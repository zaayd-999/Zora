import { targetParams } from '@/graphql/containers';
import { graphqlRequest } from '@/graphql/client';

export type Mode = 'FULL' | 'SCHEMA' | 'TABLE' | 'TABLESPACE' | 'TRANSPORTABLE';
export type Operation = 'EXPORT' | 'IMPORT';
export type Remap = { source: string; target: string };
export type MigrationInput = {
  serverId: string; container?: string | null; operation: Operation; mode: Mode; jobName: string; directory: string;
  dumpFiles: string[]; logFile: string; schemas: string[]; tables: string[]; tablespaces: string[];
  parallel: number; content: string; compression: string; tableExistsAction: string;
  schemaRemaps: Remap[]; tablespaceRemaps: Remap[]; tableRemaps: (Remap & { schema: string })[];
  fullTransportable: boolean; datafiles: string[];
};
export type Job = { jobName: string; ownerName: string; operation: string; mode: string; state: string; degree: number | null };
export type Inventory = { container: string; directories: { directoryName: string; directoryPath: string; owner: string }[];
  datafiles: { tablespace: string; path: string; status: string; bytes: string }[]; jobs: Job[] };
export type SchemaReport = { schema: string; tables: number; views: number; procedures: number; invalidObjects: string[]; privileges: string[] };
export type CloneInput = { serverId: string; source: string; target: string; sourcePath: string | null; targetPath: string | null; openAfterCreate: boolean };
const job = 'jobName ownerName operation mode state degree';
const report = 'schema tables views procedures invalidObjects privileges';
export async function inventory(serverId: string) {
  return (await graphqlRequest<{ migrationInventory: Inventory }>(`query($serverId: ID!, $container: String) { migrationInventory(serverId:$serverId,container:$container) { container directories { directoryName directoryPath owner } datafiles { tablespace path status bytes } jobs { ${job} } } }`, targetParams(serverId))).migrationInventory;
}
export async function preview(input: MigrationInput) { return (await graphqlRequest<{ migrationPreview: string }>('query($input: MigrationInput!) { migrationPreview(input:$input) }', { input: {...input,...targetParams(input.serverId)} })).migrationPreview; }
export async function start(input: MigrationInput) { return (await graphqlRequest<{startMigration: Job}>(`mutation($input:MigrationInput!) { startMigration(input:$input,confirmed:true) { ${job} } }`, {input:{...input,...targetParams(input.serverId)}})).startMigration; }
export async function jobAction(serverId: string, item: Job, restart: boolean) { return graphqlRequest('mutation($serverId:ID!,$container:String,$jobOwner:String!,$name:String!,$restart:Boolean!) { migrationJobAction(serverId:$serverId,container:$container,jobOwner:$jobOwner,name:$name,restart:$restart) }', {...targetParams(serverId),jobOwner:item.ownerName,name:item.jobName,restart}); }
export async function directoryAction(serverId:string,name:string,path:string|null,drop:boolean) { return graphqlRequest('mutation($serverId:ID!,$container:String,$name:String!,$path:String,$drop:Boolean!) { migrationDirectory(serverId:$serverId,container:$container,name:$name,path:$path,drop:$drop) }',{...targetParams(serverId),name,path,drop}); }
export async function clonePreview(input:CloneInput) { return (await graphqlRequest<{migrationClonePreview:string}>('query($input:MigrationCloneInput!) { migrationClonePreview(input:$input) }',{input})).migrationClonePreview; }
export async function clone(input:CloneInput) { return (await graphqlRequest<{migrationClonePdb:string}>('mutation($input:MigrationCloneInput!) { migrationClonePdb(input:$input,confirmed:true) }',{input})).migrationClonePdb; }
export async function verify(serverId:string,schema:string) { return (await graphqlRequest<{migrationVerify:SchemaReport}>(`query($serverId:ID!,$container:String,$schema:String!){migrationVerify(serverId:$serverId,container:$container,schema:$schema){${report}}}`,{...targetParams(serverId),schema})).migrationVerify; }
export async function recompile(serverId:string,schema:string) { return (await graphqlRequest<{migrationRecompile:SchemaReport}>(`mutation($serverId:ID!,$container:String,$schema:String!){migrationRecompile(serverId:$serverId,container:$container,schema:$schema,confirmed:true){${report}}}`,{...targetParams(serverId),schema})).migrationRecompile; }
export type Transfer = {id:string;state:string;sourcePath:string;targetPath:string;checksum:string|null;message:string};
export type TransferInput = {sourceServerId:string;targetServerId:string;sourceDirectory:string|null;sourceFile:string;targetDirectory:string;sourceContainer?:string|null;targetContainer?:string|null};
const transferFields='id state sourcePath targetPath checksum message';
export async function startTransfer(input:TransferInput){return (await graphqlRequest<{startMigrationTransfer:Transfer}>(`mutation($input:MigrationTransferInput!){startMigrationTransfer(input:$input,confirmed:true){${transferFields}}}`,{input:{...input,sourceServerId:targetParams(input.sourceServerId).serverId,targetServerId:targetParams(input.targetServerId).serverId,sourceContainer:targetParams(input.sourceServerId).container,targetContainer:targetParams(input.targetServerId).container}})).startMigrationTransfer;}
export async function getTransfer(id:string){return (await graphqlRequest<{migrationTransfer:Transfer}>(`query($id:ID!){migrationTransfer(id:$id){${transferFields}}}`,{id})).migrationTransfer;}
export async function tablespaceState(serverId:string,name:string,readOnly:boolean){return graphqlRequest('mutation($serverId:ID!,$container:String,$name:String!,$readOnly:Boolean!){migrationTablespaceState(serverId:$serverId,container:$container,name:$name,readOnly:$readOnly,confirmed:true)}',{...targetParams(serverId),name,readOnly});}
