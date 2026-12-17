import { useEffect, useState } from 'react';
import { listServers, type Server } from '@/graphql/servers';
import { type OracleTarget, targetKey } from '@/graphql/containers';
import OracleTargetSelect from '@/components/OracleTargetSelect';
import { OracleWorkspaceContext } from '@/components/OracleWorkspaceContext';
import {
  Alert,
  Box,
  Button,
  MenuItem,
  Paper,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import {
  ArrowRight,
  Code2,
  ChevronRight,
  Database,
  Gauge,
  HardDrive,
  LayoutDashboard,
  LockKeyhole,
  LogOut,
  Network,
  Settings,
  ShieldCheck,
  Table2,
  Users,
  Archive,
  CalendarClock,
  type LucideIcon,
} from 'lucide-react';
import ZoraIcon from '@/components/ZoraIcon';
import AdministrationPage from '@/pages/AdministrationPage';
import DatabasesPage from '@/pages/DatabasesPage';
import DataPumpPage from '@/pages/MigrationWorkspace';
import DashboardPage from './oracle/DashboardPage';
import TablesPage from './oracle/TablesPage';

function SqlEditorPage() {
  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, p: { xs: 3, lg: 6 }, color: '#202124' }}>
      <Typography color="text.secondary" sx={{ fontSize: 13, mb: 1 }}>
        Oracle workspace / SQL &amp; PL/SQL Console
      </Typography>
      <Typography component="h1" sx={{ fontSize: 30, fontWeight: 600, mb: 1 }}>
        SQL &amp; PL/SQL Console
      </Typography>
      <Typography color="text.secondary" sx={{ mb: 4 }}>
        Write and run queries against your Oracle database.
      </Typography>
      <Paper variant="outlined" sx={{ overflow: 'hidden', borderRadius: 2 }}>
        <Box
          sx={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 2,
            px: 2,
            py: 1.5,
            borderBottom: '1px solid #eeeae4',
          }}
        >
          <Typography sx={{ fontSize: 13, fontWeight: 600 }}>Query</Typography>
          <Tooltip title="Connect an Oracle backend before running queries.">
            <span>
              <Button
                disabled
                endIcon={<ArrowRight size={15} />}
                variant="contained"
                sx={{ bgcolor: '#c94735', textTransform: 'none' }}
              >
                Run query
              </Button>
            </span>
          </Tooltip>
        </Box>
        <TextField
          fullWidth
          multiline
          minRows={12}
          placeholder="-- Enter an Oracle SQL query"
          aria-label="SQL query editor"
          sx={{
            '& .MuiInputBase-root': {
              alignItems: 'flex-start',
              fontFamily: 'monospace',
              fontSize: 13,
              bgcolor: '#fff',
            },
          }}
        />
        <Alert severity="info" sx={{ borderRadius: 0 }}>
          Query execution is unavailable until an Oracle backend connection is configured.
        </Alert>
      </Paper>
    </Box>
  );
}

function UnavailableSectionPage({ title }: { title: string }) {
  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, p: { xs: 3, lg: 6 }, color: '#202124' }}>
      <Typography color="text.secondary" sx={{ fontSize: 13, mb: 1 }}>
        Oracle workspace / {title}
      </Typography>
      <Typography component="h1" sx={{ fontSize: 30, fontWeight: 600, mb: 1 }}>
        {title}
      </Typography>
      <Paper variant="outlined" sx={{ mt: 4, p: 5, textAlign: 'center', borderRadius: 2 }}>
        <Database size={32} color="#888" aria-hidden="true" />
        <Typography component="h2" sx={{ fontSize: 18, fontWeight: 600, mt: 2 }}>
          This section is not connected yet
        </Typography>
        <Typography color="text.secondary" sx={{ mt: 1 }}>
          Connect an Oracle backend to view and manage {title.toLowerCase()}.
        </Typography>
      </Paper>
    </Box>
  );
}

const navigationGroups: {
  label: string;
  items: { label: string; href: string; icon: LucideIcon; activeView: string }[];
}[] = [
  {
    label: 'OVERVIEW',
    items: [
      { label: 'Dashboard', href: '#/oracle/overview', icon: LayoutDashboard, activeView: 'overview' },
    ],
  },
  {
    label: 'DATABASE MANAGEMENT',
    items: [
      { label: 'Databases & PDBs', href: '#/oracle/databases', icon: Database, activeView: 'databases' },
      { label: 'Users & Roles', href: '#/oracle/users', icon: Users, activeView: 'users' },
      { label: 'Schema Objects', href: '#/oracle/tables', icon: Table2, activeView: 'tables' },
      { label: 'Tablespaces & Storage', href: '#/oracle/storage', icon: HardDrive, activeView: 'storage' },
      { label: 'Performance', href: '#/oracle/performance', icon: Gauge, activeView: 'performance' },
      { label: 'Security & Auditing', href: '#/oracle/security', icon: ShieldCheck, activeView: 'security' },
      { label: 'Backup & Recovery', href: '#/oracle/backup', icon: Archive, activeView: 'backup' },
      { label: 'Data Pump', href: '#/oracle/datapump', icon: Archive, activeView: 'datapump' },
      { label: 'Sessions & Locks', href: '#/oracle/sessions', icon: LockKeyhole, activeView: 'sessions' },
      { label: 'Connectivity', href: '#/oracle/connectivity', icon: Network, activeView: 'connectivity' },
      { label: 'SQL & PL/SQL Console', href: '#/oracle/sql', icon: Code2, activeView: 'sql' },
      { label: 'Jobs & Scheduler', href: '#/oracle/jobs', icon: CalendarClock, activeView: 'jobs' },
      { label: 'Administration Settings', href: '#/oracle/settings', icon: Settings, activeView: 'settings' },
    ],
  },
];

export default function OraclePage({
  tables = false,
  sqlEditor = false,
  view,
  onLogout,
}: {
  tables?: boolean;
  sqlEditor?: boolean;
  view?: string;
  onLogout: () => void;
}) {
  const [servers,setServers]=useState<Server[]>([]);
  const [target,setTarget]=useState<OracleTarget>(()=>({serverId:sessionStorage.getItem('zora.activeOracleRegistration')??'',container:''}));
  const [loading,setLoading]=useState(true);
  const [error,setError]=useState<string|null>(null);
  useEffect(()=>{
    let current=true;
    listServers().then(items=>{if(current){setServers(items);setTarget(t=>items.some(s=>s.id===t.serverId)?t:{serverId:items[0]?.id??'',container:''});}})
      .catch(e=>{if(current)setError(e instanceof Error?e.message:'Could not load servers.');})
      .finally(()=>{if(current)setLoading(false);});
    return ()=>{current=false;};
  },[]);
  const activeView = view ?? (sqlEditor ? 'sql' : tables ? 'tables' : 'overview');

  return (
    <>
      <Box
        sx={{
          display: 'flex',
          flexDirection: { xs: 'column', md: 'row' },
          minHeight: '100vh',
          bgcolor: '#f6f5f2',
        }}
      >
        <Box
          sx={{
            display: { xs: 'flex', md: 'none' },
            alignItems: 'center',
            gap: 1.25,
            px: 2,
            py: 1,
            bgcolor: 'white',
            borderBottom: '1px solid #e8e5df',
          }}
        >
          <ZoraIcon size={32} />
          <TextField
            select
            size="small"
            fullWidth
            label="Oracle section"
            value={activeView}
            onChange={(event) => {
              const item = navigationGroups
                .flatMap((group) => group.items)
                .find((candidate) => candidate.activeView === event.target.value);
              if (item) window.location.hash = item.href;
            }}
          >
            {navigationGroups.flatMap((group) =>
              group.items.map((item) => (
                <MenuItem key={item.activeView} value={item.activeView}>
                  {item.label}
                </MenuItem>
              )),
            )}
          </TextField>
        </Box>
        <Box
          component="aside"
          sx={{
            display: { xs: 'none', md: 'flex' },
            width: 248,
            flexShrink: 0,
            flexDirection: 'column',
            p: 2,
            bgcolor: '#fff',
            borderRight: { xs: 'none', md: '1px solid #e8e5df' },
            borderBottom: { xs: '1px solid #e8e5df', md: 'none' },
          }}
        >
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25, px: 1.25, py: 1.5, mb: 2 }}>
            <ZoraIcon size={36} />
            <Box>
              <Typography sx={{ fontSize: 14, fontWeight: 700 }}>Zora</Typography>
              <Typography color="text.secondary" sx={{ fontSize: 10 }}>
                ORACLE DATABASE MANAGEMENT
              </Typography>
            </Box>
          </Box>
          <Box component="nav" aria-label="Oracle workspace navigation">
            {navigationGroups.map(({ label: groupLabel, items }) => (
              <Box key={groupLabel} sx={{ mb: 2 }}>
                <Typography
                  sx={{
                    px: 1.5,
                    mb: 0.75,
                    fontSize: 10,
                    fontWeight: 600,
                    letterSpacing: 1,
                    color: '#8a8a8a',
                  }}
                >
                  {groupLabel}
                </Typography>
                {items.map(({ label, href, icon: Icon, activeView: itemView }) => {
                  const active = activeView === itemView;
                  return (
                    <Button
                      key={itemView}
                      href={href}
                      aria-current={active ? 'page' : undefined}
                      startIcon={<Icon size={17} />}
                      endIcon={<ChevronRight size={15} />}
                      fullWidth
                      sx={{
                        justifyContent: 'space-between',
                        px: 1.5,
                        py: 0.95,
                        mb: 0.35,
                        color: active ? '#bd4937' : '#62656c',
                        bgcolor: active ? '#fff0eb' : 'transparent',
                        fontSize: 11.5,
                        fontWeight: active ? 600 : 400,
                        textTransform: 'none',
                        '& .MuiButton-startIcon': { mr: 1.1 },
                        '& .MuiButton-endIcon': { ml: 'auto' },
                        '&:hover': { bgcolor: active ? '#fff0eb' : '#f7f6f3' },
                      }}
                    >
                      {label}
                    </Button>
                  );
                })}
              </Box>
            ))}
          </Box>
          <Paper
            variant="outlined"
            sx={{ mt: { xs: 1.5, md: 'auto' }, p: 1.5, borderColor: '#eeeae4', borderRadius: 1.5 }}
          >
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.5 }}>
              <Database size={14} color="#888" />
              <Typography sx={{ fontSize: 11, fontWeight: 600 }}>Database connection</Typography>
            </Box>
            <Typography color="text.secondary" sx={{ fontSize: 10 }}>
              Not connected
            </Typography>
          </Paper>
          <Button
            fullWidth
            startIcon={<LogOut size={16} />}
            onClick={onLogout}
            sx={{
              mt: 1,
              justifyContent: 'flex-start',
              color: '#62656c',
              fontSize: 12,
              textTransform: 'none',
            }}
          >
            Sign out
          </Button>
        </Box>
        <Box sx={{flex:1,minWidth:0}}>
          <OracleWorkspaceContext.Provider value={{target,servers,loading,error}}>
            {activeView!=='datapump'&&<Paper variant="outlined" sx={{mx:{xs:2,md:3},mt:2,p:2,borderColor:'#e8e5df',borderRadius:2}}>
              <Typography sx={{fontWeight:600,mb:1}}>Active Oracle connection</Typography>
              {error&&<Alert severity="error">{error}</Alert>}
              <Box sx={{maxWidth:520}}><OracleTargetSelect label="Active" servers={servers} value={target} onChange={value=>{setTarget(value);sessionStorage.setItem('zora.activeOracleRegistration',value.serverId);}}/></Box>
              {target.container&&<Typography color="text.secondary" sx={{fontSize:12,mt:1}}>Container: {target.container}</Typography>}
            </Paper>}
            <Box key={targetKey(target)} sx={{minWidth:0}}>
        {activeView!=='datapump'&&!targetKey(target) ? (
          <Alert severity="info" sx={{m:3}}>Select an Oracle server and container before using this workspace.</Alert>
        ) : activeView==='databases'&&target.container!=='CDB$ROOT' ? (
          <Alert severity="info" sx={{m:3}}>Select CDB$ROOT on a root registration to administer PDBs.</Alert>
        ) : ['tables','users','settings'].includes(activeView)&&target.container==='CDB$ROOT' ? (
          <Alert severity="info" sx={{m:3}}>Select an application PDB to manage local tables, users and roles.</Alert>
        ) : activeView === 'tables' ? (
          <TablesPage />
        ) : activeView === 'sql' ? (
          <SqlEditorPage />
        ) : activeView === 'overview' ? (
          <DashboardPage />
        ) : activeView === 'users' ? (
          <AdministrationPage initialTab="user" />
        ) : activeView === 'settings' ? (
          <AdministrationPage />
        ) : activeView === 'databases' ? (
          <DatabasesPage />
        ) : activeView === 'datapump' ? (
          <DataPumpPage />
        ) : (
          <UnavailableSectionPage
            title={navigationGroups.flatMap((group) => group.items).find((item) => item.activeView === activeView)?.label ?? 'Dashboard'}
          />
        )}
            </Box>
          </OracleWorkspaceContext.Provider>
        </Box>
      </Box>
    </>
  );
}
