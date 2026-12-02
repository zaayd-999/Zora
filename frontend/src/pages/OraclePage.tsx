import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Collapse,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  LinearProgress,
  MenuItem,
  Paper,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import {
  Activity,
  ArrowRight,
  ArrowUpRight,
  Boxes,
  Code2,
  ChevronRight,
  Cpu,
  Database,
  Gauge,
  HardDrive,
  Layers,
  LayoutDashboard,
  LockKeyhole,
  LogOut,
  Network,
  Plus,
  RefreshCw,
  Server,
  Settings,
  ShieldCheck,
  Table2,
  Users,
  Archive,
  CalendarClock,
  X,
  type LucideIcon,
} from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import AdministrationPage from '@/pages/AdministrationPage';
import DatabasesPage from '@/pages/DatabasesPage';
import DataPumpPage from '@/pages/DataPumpPage';
import { getDashboard, type DashboardOverview } from '@/graphql/dashboard';
import { listServers, type Server as OracleServer } from '@/graphql/servers';
import { listTables, type SchemaTable } from '@/graphql/tables';
import { createOracleTable, type TableColumnInput } from '@/graphql/administration';

const metricCards: {
  label: string;
  icon: LucideIcon;
  value: (dashboard: DashboardOverview | null) => string;
  detail: (dashboard: DashboardOverview | null) => string;
}[] = [
  {
    label: 'Database status',
    icon: Database,
    value: (dashboard) => dashboard?.databaseStatus ?? '—',
    detail: (dashboard) => dashboard?.databaseName ?? 'Open mode unavailable',
  },
  {
    label: 'Instance status',
    icon: Activity,
    value: (dashboard) => dashboard?.instanceStatus ?? '—',
    detail: () => 'Oracle instance state',
  },
  {
    label: 'Container database',
    icon: Boxes,
    value: (dashboard) => dashboard?.containerDatabase == null ? '—' : dashboard.containerDatabase ? 'Yes' : 'No',
    detail: () => 'CDB configuration',
  },
  {
    label: 'Pluggable databases',
    icon: Layers,
    value: (dashboard) => dashboard?.pluggableDatabases?.toLocaleString() ?? '—',
    detail: () => 'PDB count',
  },
  {
    label: 'Active sessions',
    icon: Users,
    value: (dashboard) => dashboard?.activeSessions?.toLocaleString() ?? '—',
    detail: () => 'Active user sessions',
  },
  {
    label: 'Tablespace usage',
    icon: HardDrive,
    value: (dashboard) => dashboard?.tablespaceUsedMb == null || dashboard.tablespaceAllocatedMb == null
      ? '—'
      : `${formatMb(dashboard.tablespaceUsedMb)} / ${formatMb(dashboard.tablespaceAllocatedMb)}`,
    detail: () => 'Used / allocated (MB)',
  },
  {
    label: 'Server CPU',
    icon: Cpu,
    value: (dashboard) => dashboard?.cpuPercent == null ? '—' : `${dashboard.cpuPercent.toFixed(1)}%`,
    detail: () => 'Host CPU utilization',
  },
  {
    label: 'SGA memory',
    icon: Gauge,
    value: (dashboard) => dashboard?.sgaAllocatedMb == null ? '—' : `${formatMb(dashboard.sgaAllocatedMb)} MB`,
    detail: () => 'Oracle SGA allocation',
  },
];

function formatMb(value: number) {
  return value.toLocaleString(undefined, { maximumFractionDigits: 1 });
}

function DashboardPage() {
  const [range, setRange] = useState('1h');
  const [servers, setServers] = useState<OracleServer[]>([]);
  const [selectedServerId, setSelectedServerId] = useState('');
  const [dashboard, setDashboard] = useState<DashboardOverview | null>(null);
  const [serversLoading, setServersLoading] = useState(true);
  const [dashboardLoading, setDashboardLoading] = useState(false);
  const [serversError, setServersError] = useState<string | null>(null);
  const [dashboardError, setDashboardError] = useState<string | null>(null);
  const [refreshCounter, setRefreshCounter] = useState(0);

  useEffect(() => {
    let current = true;
    listServers()
      .then((items) => {
        if (!current) return;
        setServers(items);
        setSelectedServerId((selected) =>
          items.some((server) => server.id === selected) ? selected : items[0]?.id ?? '',
        );
      })
      .catch((error: unknown) => {
        if (current) setServersError(error instanceof Error ? error.message : 'Could not load Oracle servers.');
      })
      .finally(() => {
        if (current) setServersLoading(false);
      });
    return () => {
      current = false;
    };
  }, []);

  useEffect(() => {
    if (!selectedServerId) {
      return;
    }

    let current = true;
    const timeout = window.setTimeout(() => {
      setDashboardLoading(true);
      setDashboard(null);
      setDashboardError(null);
      getDashboard(selectedServerId, range)
        .then((data) => {
          if (current) setDashboard(data);
        })
        .catch((error: unknown) => {
          if (current) {
            setDashboard(null);
            setDashboardError(error instanceof Error ? error.message : 'Could not load Oracle dashboard data.');
          }
        })
        .finally(() => {
          if (current) setDashboardLoading(false);
        });
    }, 0);
    return () => {
      current = false;
      window.clearTimeout(timeout);
    };
  }, [selectedServerId, range, refreshCounter]);

  const selectedServer = servers.find((server) => server.id === selectedServerId);
  const connectionLabel = dashboard
    ? 'Connected'
    : dashboardLoading
      ? 'Connecting'
      : dashboardError
        ? 'Connection failed'
        : selectedServer
          ? 'Not connected'
          : 'No server configured';
  const cpuSamples = dashboard?.cpuSamples ?? [];
  const cpuPoints = cpuSamples.map((sample, index) => {
    const x = cpuSamples.length === 1 ? 417.5 : 45 + (index / (cpuSamples.length - 1)) * 745;
    const y = 120 - (Math.max(0, Math.min(100, sample.cpuPercent)) / 100) * 102;
    return `${x},${y}`;
  }).join(' ');

  return (
    <Box
      sx={{
        flex: 1,
        minWidth: 0,
        color: '#252525',
        px: { xs: 2, md: 3 },
        py: 2.5,
      }}
    >
      <Box sx={{ maxWidth: 1420, mx: 'auto' }}>
        <Box
          component="header"
          sx={{
            display: 'flex',
            alignItems: { xs: 'flex-start', md: 'center' },
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 2,
            mb: 2.5,
          }}
        >
          <Box>
            <Typography component="h1" sx={{ fontSize: 24, fontWeight: 600 }}>
              Oracle Infrastructure
            </Typography>
            <Typography color="text.secondary" sx={{ fontSize: 13, mt: 0.5 }}>
              A real-time view of your database infrastructure and operations.
            </Typography>
          </Box>
          <Box sx={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 1.25 }}>
            <Box
              role="group"
              aria-label="Chart time range"
              sx={{
                display: 'flex',
                p: 0.5,
                bgcolor: 'white',
                border: '1px solid #e7e3dd',
                borderRadius: 1.5,
              }}
            >
              {['1h', '24h', '7d'].map((option) => (
                <Button
                  key={option}
                  size="small"
                  aria-pressed={range === option}
                  onClick={() => setRange(option)}
                  sx={{
                    minWidth: 38,
                    px: 1,
                    py: 0.5,
                    color: range === option ? '#bd4937' : '#687080',
                    bgcolor: range === option ? '#fff0eb' : 'transparent',
                    fontSize: 11,
                    textTransform: 'none',
                    '&:hover': { bgcolor: range === option ? '#fff0eb' : '#f7f7f7' },
                  }}
                >
                  {option}
                </Button>
              ))}
            </Box>
            <Tooltip title="Refresh dashboard data from the selected Oracle server.">
              <span>
                <Button
                  disabled={!selectedServerId || dashboardLoading}
                  onClick={() => setRefreshCounter((count) => count + 1)}
                  variant="outlined"
                  startIcon={<RefreshCw size={15} />}
                  sx={{
                    bgcolor: 'white',
                    borderColor: '#e7e3dd',
                    color: '#4a4a4a',
                    fontSize: 12,
                    textTransform: 'none',
                  }}
                >
                  Refresh
                </Button>
              </span>
            </Tooltip>
            <Button
              href="#/"
              variant="contained"
              startIcon={<Plus size={16} />}
              sx={{
                bgcolor: '#c94735',
                color: 'white',
                fontSize: 12,
                textTransform: 'none',
                '&:hover': { bgcolor: '#a93d30' },
              }}
            >
              Add Server
            </Button>
          </Box>
        </Box>

        <Paper
          variant="outlined"
          sx={{
            display: 'flex',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: 1.5,
            p: 1.5,
            mb: 2.5,
            borderColor: '#e8e5df',
            borderRadius: 2,
          }}
        >
          <Box
            aria-hidden="true"
            sx={{
              width: 44,
              height: 44,
              display: 'grid',
              placeItems: 'center',
              color: '#c94735',
              bgcolor: '#fff3ef',
              border: '1px solid #f6ded7',
              borderRadius: 1.5,
            }}
          >
            <Database size={20} />
          </Box>
          <TextField
            select
            size="small"
            label="Oracle server"
            value={selectedServerId}
            onChange={(event) => setSelectedServerId(event.target.value)}
            disabled={serversLoading || servers.length === 0}
            sx={{ minWidth: { xs: '100%', sm: 230 } }}
          >
            {servers.map((server) => (
              <MenuItem key={server.id} value={server.id}>
                {server.name}
              </MenuItem>
            ))}
          </TextField>
          <Box sx={{ minWidth: 140 }}>
            <Typography sx={{ fontSize: 12, fontWeight: 600 }}>
              {dashboard?.databaseName ?? selectedServer?.name ?? 'Oracle database'}
            </Typography>
            <Typography color="text.secondary" sx={{ fontSize: 10 }}>
              {selectedServer
                ? `${selectedServer.host}:${selectedServer.port ?? 1521}${selectedServer.serviceName ? ` / ${selectedServer.serviceName}` : ''}`
                : serversLoading ? 'Loading configured servers…' : 'Add an Oracle server to begin.'}
            </Typography>
          </Box>
          <Chip
            label={connectionLabel}
            size="small"
            sx={{
              color: dashboard ? '#28734f' : '#9b4a3d',
              bgcolor: dashboard ? '#edf8f1' : '#fff3ef',
              border: `1px solid ${dashboard ? '#d0ead9' : '#f6ded7'}`,
              fontSize: 10,
            }}
          />
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              gap: 1,
              ml: { xs: 0, md: 'auto' },
              color: '#687080',
              fontSize: 12,
            }}
          >
            <Server size={14} aria-hidden="true" />
            <span>{selectedServer ? 'Oracle JDBC connection' : 'No server selected'}</span>
          </Box>
        </Paper>

        {serversError && <Alert severity="error" sx={{ mb: 1.5 }}>{serversError}</Alert>}
        {dashboardError && <Alert severity="error" sx={{ mb: 1.5 }}>{dashboardError}</Alert>}
        {dashboard?.metricErrors.map(({ metric, message }) => (
          <Alert key={metric} severity="warning" sx={{ mb: 1 }}>
            {metric}: {message}
          </Alert>
        ))}

        <Box
          sx={{
            display: 'grid',
            gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0, 1fr))' },
            gap: 1.5,
            mb: 1.5,
          }}
        >
          {metricCards.map(({ label, detail, value, icon: Icon }) => (
            <Paper
              key={label}
              variant="outlined"
              sx={{
                minHeight: 108,
                p: 1.75,
                borderColor: '#e8e5df',
                borderRadius: 2,
              }}
            >
              <Box sx={{ display: 'flex', justifyContent: 'space-between', color: '#85858b' }}>
                <Typography color="text.secondary" sx={{ fontSize: 11 }}>
                  {label}
                </Typography>
                <Icon size={15} aria-hidden="true" />
              </Box>
              <Typography sx={{ mt: 1.1, fontSize: 21, lineHeight: 1.2, color: dashboard ? '#252525' : '#7f8389' }}>
                {value(dashboard)}
              </Typography>
              <Typography color="text.secondary" sx={{ mt: 0.7, fontSize: 10 }}>
                {detail(dashboard)}
              </Typography>
            </Paper>
          ))}
        </Box>

        <Paper
          component="section"
          aria-labelledby="cpu-chart-title"
          variant="outlined"
          sx={{ mb: 1.5, borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}
        >
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              px: 2,
              py: 1.5,
              borderBottom: '1px solid #eeeae4',
            }}
          >
            <Typography id="cpu-chart-title" component="h2" sx={{ fontSize: 13, fontWeight: 600 }}>
              CPU utilization
            </Typography>
            <Chip
              size="small"
              label={dashboard?.cpuPercent == null ? 'No telemetry' : `${dashboard.cpuPercent.toFixed(1)}% current`}
              sx={{ bgcolor: '#f7f6f3', color: '#777', fontSize: 10 }}
            />
          </Box>
          <Box sx={{ position: 'relative', minHeight: 185, px: { xs: 1, sm: 3 }, py: 1.5 }}>
            <svg
              role="img"
              aria-label={`CPU utilization chart for the last ${range}${cpuSamples.length === 0 ? '; no telemetry is available' : ''}`}
              viewBox="0 0 800 150"
              preserveAspectRatio="none"
              style={{ display: 'block', width: '100%', height: 145 }}
            >
              {[18, 52, 86, 120].map((y) => (
                <line
                  key={y}
                  x1="45"
                  y1={y}
                  x2="790"
                  y2={y}
                  stroke="#e9e5df"
                  strokeDasharray="4 6"
                />
              ))}
              <text x="5" y="21" fill="#85858b" fontSize="10">100%</text>
              <text x="12" y="55" fill="#85858b" fontSize="10">75%</text>
              <text x="12" y="89" fill="#85858b" fontSize="10">50%</text>
              <text x="12" y="123" fill="#85858b" fontSize="10">25%</text>
              {cpuSamples.length > 0 && (
                <polyline points={cpuPoints} fill="none" stroke="#c94735" strokeWidth="2" />
              )}
            </svg>
            {cpuSamples.length === 0 && <Box
              sx={{
                position: 'absolute',
                inset: 0,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                pt: 2,
                pointerEvents: 'none',
              }}
            >
              <Typography color="text.secondary" sx={{ px: 2, textAlign: 'center', fontSize: 12 }}>
                {dashboardLoading
                  ? 'Loading CPU history…'
                  : range === '1h'
                    ? 'CPU history is unavailable for this Oracle account.'
                    : 'Oracle live metric history covers the last hour; longer history is unavailable.'}
              </Typography>
            </Box>}
          </Box>
        </Paper>

        <Paper
          component="section"
          aria-labelledby="tablespace-health-title"
          variant="outlined"
          sx={{ borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}
        >
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              px: 2,
              py: 1.5,
              borderBottom: '1px solid #eeeae4',
            }}
          >
            <Typography
              id="tablespace-health-title"
              component="h2"
              sx={{ fontSize: 13, fontWeight: 600 }}
            >
              Tablespace health
            </Typography>
            <Button
              href="#/oracle/tables"
              endIcon={<ArrowUpRight size={14} />}
              sx={{ color: '#687080', fontSize: 11, textTransform: 'none' }}
            >
              View all
            </Button>
          </Box>
          <Box
            sx={{
              minHeight: 145,
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'center',
              gap: 1.5,
              px: 2,
              py: 2,
            }}
            aria-label="Tablespace usage"
          >
            {dashboardLoading && [1, 2, 3].map((row) => (
              <Box
                key={row}
                aria-hidden="true"
                sx={{ display: 'grid', gridTemplateColumns: '62px 1fr 42px', gap: 1.5, alignItems: 'center' }}
              >
                <Skeleton animation={false} variant="text" width={48} height={18} />
                <Skeleton animation={false} variant="rounded" height={5} />
                <Skeleton animation={false} variant="text" width={32} height={18} />
              </Box>
            ))}
            {!dashboardLoading && dashboard?.tablespaces.map((tablespace) => (
              <Box
                key={tablespace.name}
                sx={{ display: 'grid', gridTemplateColumns: '90px 1fr 48px', gap: 1.5, alignItems: 'center' }}
              >
                <Typography noWrap sx={{ fontSize: 10 }}>{tablespace.name}</Typography>
                <LinearProgress
                  variant="determinate"
                  value={Math.max(0, Math.min(100, tablespace.usagePercent ?? 0))}
                  sx={{
                    height: 6,
                    borderRadius: 4,
                    bgcolor: '#eeeae4',
                    '& .MuiLinearProgress-bar': { bgcolor: (tablespace.usagePercent ?? 0) >= 90 ? '#c94735' : '#d58a46' },
                  }}
                />
                <Typography sx={{ textAlign: 'right', fontSize: 10 }}>
                  {tablespace.usagePercent == null ? '—' : `${tablespace.usagePercent.toFixed(0)}%`}
                </Typography>
              </Box>
            ))}
            {!dashboardLoading && (!dashboard || dashboard.tablespaces.length === 0) && (
              <Typography color="text.secondary" sx={{ textAlign: 'center', fontSize: 11 }}>
                {dashboardError ? 'Tablespace data is unavailable.' : 'No tablespace data returned.'}
              </Typography>
            )}
          </Box>
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 1,
              px: 2,
              py: 1.25,
              borderTop: '1px solid #eeeae4',
            }}
          >
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, color: '#687080' }}>
              <HardDrive size={14} aria-hidden="true" />
              <Typography sx={{ fontSize: 11 }}>Total allocated</Typography>
              <Typography sx={{ color: '#333', fontSize: 11 }}>
                {dashboard?.tablespaceAllocatedMb == null ? '—' : `${formatMb(dashboard.tablespaceAllocatedMb)} MB`}
              </Typography>
            </Box>
            <Typography color="text.secondary" sx={{ fontSize: 10 }}>
              {dashboard?.tablespaceUsedMb == null
                ? 'Storage data unavailable'
                : `${formatMb(dashboard.tablespaceUsedMb)} MB used`}
            </Typography>
          </Box>
        </Paper>
      </Box>
    </Box>
  );
}

const tableColumnTypes = ['NUMBER', 'VARCHAR2(255)', 'DATE', 'TIMESTAMP', 'CLOB'];
const isOracleId = (v: string) => /^[A-Za-z][A-Za-z0-9_]{0,29}$/.test(v);

function TablesPage() {
  const [servers, setServers] = useState<OracleServer[]>([]);
  const [selectedServerId, setSelectedServerId] = useState('');
  const [tables, setTables] = useState<SchemaTable[]>([]);
  const [loadingServers, setLoadingServers] = useState(true);
  const [loadingTables, setLoadingTables] = useState(false);
  const [serversError, setServersError] = useState<string | null>(null);
  const [tablesError, setTablesError] = useState<string | null>(null);
  const [refreshCounter, setRefreshCounter] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);

  useEffect(() => {
    let current = true;
    listServers()
      .then((items) => {
        if (!current) return;
        setServers(items);
        setSelectedServerId((prev) =>
          items.some((s) => s.id === prev) ? prev : items[0]?.id ?? '',
        );
      })
      .catch((err: unknown) => {
        if (current) setServersError(err instanceof Error ? err.message : 'Could not load servers.');
      })
      .finally(() => { if (current) setLoadingServers(false); });
    return () => { current = false; };
  }, []);

  useEffect(() => {
    if (!selectedServerId) return;
    let current = true;
    const timeout = window.setTimeout(() => {
      setLoadingTables(true);
      setTables([]);
      setTablesError(null);
      listTables(selectedServerId)
        .then((rows) => { if (current) setTables(rows); })
        .catch((err: unknown) => { if (current) setTablesError(err instanceof Error ? err.message : 'Could not load tables.'); })
        .finally(() => { if (current) setLoadingTables(false); });
    }, 0);
    return () => {
      current = false;
      window.clearTimeout(timeout);
    };
  }, [selectedServerId, refreshCounter]);

  const selectedServer = servers.find((s) => s.id === selectedServerId);

  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, px: { xs: 2, md: 3 }, py: 2.5, color: '#202124' }}>
      <Box sx={{ maxWidth: 1180, mx: 'auto' }}>
        {/* Header */}
        <Box
          sx={{
            display: 'flex',
            alignItems: { xs: 'flex-start', sm: 'center' },
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 2,
            mb: 2.5,
          }}
        >
          <Box>
            <Typography color="text.secondary" sx={{ fontSize: 13 }}>
              Oracle workspace / Schema Objects
            </Typography>
            <Typography component="h1" sx={{ fontSize: 24, fontWeight: 600, mt: 0.25 }}>
              Schema Objects
            </Typography>
            <Typography color="text.secondary" sx={{ fontSize: 13, mt: 0.5 }}>
              Browse and manage tables in your Oracle schema.
            </Typography>
          </Box>
          <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
            <Tooltip title="Reload table list from the selected server.">
              <span>
                <Button
                  disabled={!selectedServerId || loadingTables}
                  onClick={() => setRefreshCounter((n) => n + 1)}
                  variant="outlined"
                  startIcon={<RefreshCw size={15} />}
                  sx={{
                    bgcolor: 'white',
                    borderColor: '#e7e3dd',
                    color: '#4a4a4a',
                    fontSize: 12,
                    textTransform: 'none',
                  }}
                >
                  Refresh
                </Button>
              </span>
            </Tooltip>
            <Button
              disabled={!selectedServerId}
              onClick={() => setCreateOpen(true)}
              variant="contained"
              startIcon={<Plus size={16} />}
              sx={{
                bgcolor: '#c94735',
                color: 'white',
                fontSize: 12,
                textTransform: 'none',
                '&:hover': { bgcolor: '#a93d30' },
              }}
            >
              Create table
            </Button>
          </Box>
        </Box>

        {/* Server picker */}
        <Paper
          variant="outlined"
          sx={{
            display: 'flex',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: 1.5,
            p: 1.5,
            mb: 2.5,
            borderColor: '#e8e5df',
            borderRadius: 2,
          }}
        >
          <Box
            aria-hidden="true"
            sx={{
              width: 44,
              height: 44,
              display: 'grid',
              placeItems: 'center',
              color: '#c94735',
              bgcolor: '#fff3ef',
              border: '1px solid #f6ded7',
              borderRadius: 1.5,
            }}
          >
            <Table2 size={20} />
          </Box>
          <TextField
            select
            size="small"
            label="Oracle server"
            value={selectedServerId}
            onChange={(e) => setSelectedServerId(e.target.value)}
            disabled={loadingServers || servers.length === 0}
            sx={{ minWidth: { xs: '100%', sm: 230 } }}
          >
            {servers.map((s) => (
              <MenuItem key={s.id} value={s.id}>
                {s.name}
              </MenuItem>
            ))}
          </TextField>
          {selectedServer && (
            <Typography color="text.secondary" sx={{ fontSize: 11 }}>
              {selectedServer.host}:{selectedServer.port ?? 1521}
              {selectedServer.serviceName ? ` / ${selectedServer.serviceName}` : ''}
            </Typography>
          )}
          {!loadingServers && tables.length > 0 && (
            <Chip
              label={`${tables.length} table${tables.length === 1 ? '' : 's'}`}
              size="small"
              sx={{ ml: 'auto', bgcolor: '#f0f4f8', color: '#555', fontSize: 10 }}
            />
          )}
        </Paper>

        {serversError && <Alert severity="error" sx={{ mb: 2 }}>{serversError}</Alert>}
        {tablesError && <Alert severity="error" sx={{ mb: 2 }}>{tablesError}</Alert>}

        {/* Table listing */}
        <Paper variant="outlined" sx={{ borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}>
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              px: 2,
              py: 1.5,
              borderBottom: '1px solid #eeeae4',
            }}
          >
            <Typography component="h2" sx={{ fontSize: 13, fontWeight: 600 }}>
              Tables
            </Typography>
            {loadingTables && (
              <CircularProgress size={16} sx={{ color: '#c94735' }} />
            )}
          </Box>

          {/* Loading skeletons */}
          {loadingTables && (
            <Box sx={{ px: 2, py: 2 }}>
              {[1, 2, 3, 4, 5].map((row) => (
                <Box
                  key={row}
                  sx={{ display: 'grid', gridTemplateColumns: '2fr 1fr 1fr', gap: 2, mb: 1.5 }}
                  aria-hidden="true"
                >
                  <Skeleton variant="text" height={20} />
                  <Skeleton variant="text" height={20} />
                  <Skeleton variant="text" height={20} />
                </Box>
              ))}
            </Box>
          )}

          {/* Empty state */}
          {!loadingTables && !tablesError && tables.length === 0 && (
            <Box sx={{ p: 5, textAlign: 'center' }}>
              <Table2 size={32} color="#bbb" />
              <Typography sx={{ mt: 2, fontWeight: 600, color: '#555' }}>
                {selectedServerId ? 'No tables found in this schema.' : 'Select a server to view its tables.'}
              </Typography>
              {selectedServerId && (
                <Typography color="text.secondary" sx={{ mt: 0.75, fontSize: 12 }}>
                  Use <strong>Create table</strong> to add the first table to this schema.
                </Typography>
              )}
            </Box>
          )}

          {/* Table data */}
          {!loadingTables && tables.length > 0 && (
            <Table size="small" aria-label="Schema tables">
              <TableHead>
                <TableRow sx={{ bgcolor: '#faf9f7' }}>
                  <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
                    Table name
                  </TableCell>
                  <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
                    Row count
                  </TableCell>
                  <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
                    Tablespace
                  </TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {tables.map((table) => (
                  <TableRow
                    key={table.name}
                    hover
                    sx={{ '&:last-child td': { border: 0 }, '& td': { borderColor: '#eeeae4' } }}
                  >
                    <TableCell sx={{ fontSize: 12, fontFamily: 'monospace', color: '#252525' }}>
                      {table.name}
                    </TableCell>
                    <TableCell sx={{ fontSize: 12, color: '#687080' }}>
                      {table.numRows == null ? (
                        <Typography component="span" sx={{ fontSize: 11, color: '#bbb' }}>—</Typography>
                      ) : (
                        table.numRows.toLocaleString()
                      )}
                    </TableCell>
                    <TableCell sx={{ fontSize: 12, color: '#687080' }}>
                      {table.tablespace ?? (
                        <Typography component="span" sx={{ fontSize: 11, color: '#bbb' }}>—</Typography>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </Paper>
      </Box>

      {/* Create table dialog */}
      <CreateTableDialog
        open={createOpen}
        serverId={selectedServerId}
        serverName={selectedServer?.name ?? ''}
        onClose={() => setCreateOpen(false)}
        onCreated={() => {
          setCreateOpen(false);
          setRefreshCounter((n) => n + 1);
        }}
      />
    </Box>
  );
}

function CreateTableDialog({
  open,
  serverId,
  serverName,
  onClose,
  onCreated,
}: {
  open: boolean;
  serverId: string;
  serverName: string;
  onClose: () => void;
  onCreated: () => void;
}) {
  const [tableName, setTableName] = useState('');
  const [columns, setColumns] = useState<TableColumnInput[]>([{ name: 'id', dataType: 'NUMBER' }]);
  const [adminPassword, setAdminPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function reset() {
    setTableName('');
    setColumns([{ name: 'id', dataType: 'NUMBER' }]);
    setAdminPassword('');
    setError(null);
  }

  const columnsValid =
    columns.length > 0 &&
    columns.length <= 50 &&
    columns.every((c) => isOracleId(c.name) && tableColumnTypes.includes(c.dataType)) &&
    new Set(columns.map((c) => c.name.toUpperCase())).size === columns.length;

  const valid = Boolean(serverId && adminPassword) && isOracleId(tableName) && columnsValid;

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!valid) return;
    setSubmitting(true);
    setError(null);
    try {
      await createOracleTable(serverId, tableName, columns, adminPassword);
      reset();
      onCreated();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Table creation failed.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Dialog
      open={open}
      onClose={() => { if (!submitting) { reset(); onClose(); } }}
      fullWidth
      maxWidth="sm"
      aria-labelledby="create-table-dialog-title"
    >
      <DialogTitle
        id="create-table-dialog-title"
        sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', pb: 1 }}
      >
        <Typography sx={{ fontSize: 16, fontWeight: 600 }}>Create table</Typography>
        <IconButton
          size="small"
          aria-label="Close dialog"
          onClick={() => { if (!submitting) { reset(); onClose(); } }}
        >
          <X size={16} />
        </IconButton>
      </DialogTitle>

      <Box component="form" onSubmit={handleSubmit}>
        <DialogContent sx={{ pt: 1 }}>
          <Alert severity="info" sx={{ mb: 2.5, fontSize: 12 }}>
            The Oracle account for <strong>{serverName || 'the selected server'}</strong> must have
            CREATE TABLE privilege. Tables are created in that account's current schema.
          </Alert>

          <TextField
            fullWidth
            label="Table name"
            value={tableName}
            onChange={(e) => setTableName(e.target.value)}
            error={tableName.length > 0 && !isOracleId(tableName)}
            helperText="Start with a letter; letters, numbers, underscores — up to 30 characters."
            autoComplete="off"
            sx={{ mb: 3 }}
          />

          <TextField
            fullWidth
            type="password"
            label="Oracle administrator password"
            value={adminPassword}
            onChange={(e) => setAdminPassword(e.target.value)}
            helperText="Used only to authorize this operation and not saved."
            autoComplete="current-password"
            sx={{ mb: 3 }}
          />

          <Typography sx={{ fontWeight: 600, mb: 1.5, fontSize: 13 }}>Columns</Typography>
          {columns.map((col, idx) => (
            <Box key={idx} sx={{ display: 'flex', gap: 1.5, mb: 1.5, flexWrap: 'wrap', alignItems: 'flex-start' }}>
              <TextField
                label="Column name"
                value={col.name}
                size="small"
                error={col.name.length > 0 && !isOracleId(col.name)}
                onChange={(e) => {
                  const name = e.target.value;
                  setColumns((prev) => prev.map((c, i) => i === idx ? { ...c, name } : c));
                }}
                sx={{ flex: 1, minWidth: 130 }}
              />
              <TextField
                select
                label="Type"
                value={col.dataType}
                size="small"
                onChange={(e) => {
                  const dataType = e.target.value;
                  setColumns((prev) => prev.map((c, i) => i === idx ? { ...c, dataType } : c));
                }}
                sx={{ minWidth: 160 }}
              >
                {tableColumnTypes.map((t) => (
                  <MenuItem key={t} value={t}>{t}</MenuItem>
                ))}
              </TextField>
              <Button
                type="button"
                size="small"
                disabled={columns.length === 1}
                onClick={() => setColumns((prev) => prev.filter((_, i) => i !== idx))}
                sx={{ minWidth: 0, color: '#9b4a3d', textTransform: 'none', mt: 0.5 }}
              >
                Remove
              </Button>
            </Box>
          ))}

          <Button
            type="button"
            startIcon={<Plus size={15} />}
            disabled={columns.length >= 50}
            onClick={() => setColumns((prev) => [...prev, { name: '', dataType: 'VARCHAR2(255)' }])}
            sx={{ fontSize: 12, textTransform: 'none', color: '#62656c', mb: 1 }}
          >
            Add column
          </Button>

          <Collapse in={!columnsValid && columns.length > 1}>
            <Alert severity="warning" sx={{ mt: 1, fontSize: 12 }}>
              Column names must be valid and unique. A table can have at most 50 columns.
            </Alert>
          </Collapse>

          {error && <Alert severity="error" sx={{ mt: 2, fontSize: 12 }}>{error}</Alert>}
        </DialogContent>

        <DialogActions sx={{ px: 3, pb: 2.5 }}>
          <Button
            type="button"
            onClick={() => { if (!submitting) { reset(); onClose(); } }}
            disabled={submitting}
            sx={{ textTransform: 'none', color: '#62656c' }}
          >
            Cancel
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={!valid || submitting}
            startIcon={submitting ? <CircularProgress size={14} color="inherit" /> : <Plus size={15} />}
            sx={{
              bgcolor: '#c94735',
              textTransform: 'none',
              '&:hover': { bgcolor: '#a93d30' },
            }}
          >
            {submitting ? 'Creating…' : 'Create table'}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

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
            px: 2,
            py: 1,
            bgcolor: 'white',
            borderBottom: '1px solid #e8e5df',
          }}
        >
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
            <Box
              sx={{
                width: 36,
                height: 36,
                display: 'grid',
                placeItems: 'center',
                color: '#c94735',
                bgcolor: '#fff3ef',
                border: '1px solid #f6ded7',
                borderRadius: 1.5,
              }}
            >
              <Database size={18} />
            </Box>
            <Box>
              <Typography sx={{ fontSize: 14, fontWeight: 700 }}>OraNexus</Typography>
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
        {activeView === 'tables' ? (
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
    </>
  );
}
