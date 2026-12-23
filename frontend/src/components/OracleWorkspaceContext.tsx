import { createContext, useContext } from 'react';
import type { OracleTarget } from '@/graphql/containers';
import type { Server } from '@/graphql/servers';

export type WorkspaceContext = { target: OracleTarget; servers: Server[]; loading: boolean; error: string | null };
export const OracleWorkspaceContext = createContext<WorkspaceContext>({target:{serverId:'',container:''},servers:[],loading:true,error:null});
export const useOracleWorkspace = () => useContext(OracleWorkspaceContext);
