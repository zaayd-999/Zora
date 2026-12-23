import { useOracleWorkspace } from '@/components/OracleWorkspaceContext';
import {
  Alert,
  Box,
  Button,
  Chip,
  Drawer,
  IconButton,
  Skeleton,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  Tooltip,
  Typography,
} from '@mui/material';
import { X } from 'lucide-react';
import { useEffect, useState } from 'react';
import {
  getPdbDatafiles,
  getPdbServices,
  getPdbSessions,
  type Datafile,
  type Pdb,
  type Service,
  type Session,
} from '@/graphql/pdbs';

// ─── Helpers ──────────────────────────────────────────────────────────────────

function fmtBytes(b: number) {
  if (b >= 1024 ** 3) return `${(b / 1024 ** 3).toFixed(1)} GB`;
  return `${(b / 1024 ** 2).toFixed(0)} MB`;
}

function fmtDate(iso: string | null) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString();
}

function DrawerSkeleton() {
  return (
    <Box sx={{ px: 2.5, py: 2 }}>
      {Array.from({ length: 4 }).map((_, i) => (
        <Skeleton key={i} variant="rectangular" height={36} sx={{ mb: 1, borderRadius: 1 }} />
      ))}
    </Box>
  );
}

// ─── Tab panels ───────────────────────────────────────────────────────────────

function OverviewTab({ pdb }: { pdb: Pdb }) {
  const rows: { label: string; value: React.ReactNode }[] = [
    { label: 'Name', value: <code>{pdb.name}</code> },
    { label: 'CON_ID', value: pdb.conId },
    { label: 'Open mode', value: pdb.openMode },
    { label: 'Status', value: pdb.status },
    { label: 'Restricted', value: pdb.restricted ? 'Yes' : 'No' },
    { label: 'Saved state', value: pdb.savedState ?? '—' },
    { label: 'Size', value: pdb.sizeBytes != null ? fmtBytes(pdb.sizeBytes) : '—' },
    { label: 'Created', value: fmtDate(pdb.createdAt) },
    { label: 'Active sessions', value: pdb.activeSessions ?? '—' },
  ];

  return (
    <Table size="small">
      <TableBody>
        {rows.map(({ label, value }) => (
          <TableRow key={label} sx={{ '&:last-child td': { border: 0 } }}>
            <TableCell sx={{ fontSize: 12, fontWeight: 600, color: '#687080', width: 140, borderColor: '#eeeae4' }}>
              {label}
            </TableCell>
            <TableCell sx={{ fontSize: 12, borderColor: '#eeeae4' }}>{value}</TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function DatafilesTab({ pdbName }: { pdbName: string }) {
  const {target:{serverId}}=useOracleWorkspace();
  const [files, setFiles] = useState<Datafile[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let current = true;
    getPdbDatafiles(pdbName,serverId)
      .then((d) => { if (current) setFiles(d); })
      .catch((e: unknown) => { if (current) setError(e instanceof Error ? e.message : 'Failed'); })
      .finally(() => { if (current) setLoading(false); });
    return () => { current = false; };
  }, [pdbName,serverId]);

  if (loading) return <DrawerSkeleton />;
  if (error) return <Alert severity="error" sx={{ m: 2 }}>{error}</Alert>;

  return (
    <Table size="small" aria-label="Datafiles">
      <TableHead>
        <TableRow sx={{ bgcolor: '#faf9f7' }}>
          {['File', 'Tablespace', 'Size', 'Free', 'Status'].map((h) => (
            <TableCell key={h} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>{h}</TableCell>
          ))}
        </TableRow>
      </TableHead>
      <TableBody>
        {files.map((f) => (
          <TableRow key={f.fileName} sx={{ '&:last-child td': { border: 0 }, '& td': { borderColor: '#eeeae4' } }}>
            <TableCell sx={{ fontSize: 11, fontFamily: 'monospace', maxWidth: 200, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              <Tooltip title={f.fileName}><span>{f.fileName.split('/').pop()}</span></Tooltip>
            </TableCell>
            <TableCell sx={{ fontSize: 12 }}>{f.tablespaceName}</TableCell>
            <TableCell sx={{ fontSize: 12 }}>{fmtBytes(f.sizeBytes)}</TableCell>
            <TableCell sx={{ fontSize: 12, color: f.freeBytes < f.sizeBytes * 0.1 ? '#c94735' : undefined }}>
              {fmtBytes(f.freeBytes)}
            </TableCell>
            <TableCell>
              <Chip label={f.status} size="small" sx={{ fontSize: 10, height: 20 }} />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function ServicesTab({ pdbName }: { pdbName: string }) {
  const {target:{serverId}}=useOracleWorkspace();
  const [services, setServices] = useState<Service[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let current = true;
    getPdbServices(pdbName,serverId)
      .then((d) => { if (current) setServices(d); })
      .catch((e: unknown) => { if (current) setError(e instanceof Error ? e.message : 'Failed'); })
      .finally(() => { if (current) setLoading(false); });
    return () => { current = false; };
  }, [pdbName,serverId]);

  if (loading) return <DrawerSkeleton />;
  if (error) return <Alert severity="error" sx={{ m: 2 }}>{error}</Alert>;

  return (
    <Table size="small" aria-label="Services">
      <TableHead>
        <TableRow sx={{ bgcolor: '#faf9f7' }}>
          {['Service', 'Network name', 'Status'].map((h) => (
            <TableCell key={h} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>{h}</TableCell>
          ))}
        </TableRow>
      </TableHead>
      <TableBody>
        {services.map((s) => (
          <TableRow key={s.name} sx={{ '&:last-child td': { border: 0 }, '& td': { borderColor: '#eeeae4' } }}>
            <TableCell sx={{ fontSize: 12, fontFamily: 'monospace' }}>{s.name}</TableCell>
            <TableCell sx={{ fontSize: 12 }}>{s.network ?? '—'}</TableCell>
            <TableCell>
              <Chip
                label={s.status}
                size="small"
                sx={{
                  fontSize: 10,
                  height: 20,
                  bgcolor: s.status === 'ACTIVE' ? '#edf8f1' : '#f3f3f3',
                  color: s.status === 'ACTIVE' ? '#28734f' : '#555',
                }}
              />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function SessionsTab({ pdbName }: { pdbName: string }) {
  const {target:{serverId}}=useOracleWorkspace();
  const [sessions, setSessions] = useState<Session[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let current = true;
    getPdbSessions(pdbName,serverId)
      .then((d) => { if (current) setSessions(d); })
      .catch((e: unknown) => { if (current) setError(e instanceof Error ? e.message : 'Failed'); })
      .finally(() => { if (current) setLoading(false); });
    return () => { current = false; };
  }, [pdbName,serverId]);

  if (loading) return <DrawerSkeleton />;
  if (error) return <Alert severity="error" sx={{ m: 2 }}>{error}</Alert>;
  if (sessions.length === 0) {
    return (
      <Typography color="text.secondary" sx={{ p: 3, textAlign: 'center', fontSize: 13 }}>
        No active sessions.
      </Typography>
    );
  }

  return (
    <Table size="small" aria-label="Sessions">
      <TableHead>
        <TableRow sx={{ bgcolor: '#faf9f7' }}>
          {['SID', 'Serial#', 'Username', 'Status', 'Program', 'Logon time'].map((h) => (
            <TableCell key={h} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>{h}</TableCell>
          ))}
        </TableRow>
      </TableHead>
      <TableBody>
        {sessions.map((s) => (
          <TableRow key={`${s.sid}-${s.serial}`} sx={{ '&:last-child td': { border: 0 }, '& td': { borderColor: '#eeeae4' } }}>
            <TableCell sx={{ fontSize: 12 }}>{s.sid}</TableCell>
            <TableCell sx={{ fontSize: 12 }}>{s.serial}</TableCell>
            <TableCell sx={{ fontSize: 12, fontFamily: 'monospace' }}>{s.username ?? '(background)'}</TableCell>
            <TableCell>
              <Chip
                label={s.status}
                size="small"
                sx={{
                  fontSize: 10,
                  height: 20,
                  bgcolor: s.status === 'ACTIVE' ? '#fff3ef' : '#f3f3f3',
                  color: s.status === 'ACTIVE' ? '#c94735' : '#555',
                }}
              />
            </TableCell>
            <TableCell sx={{ fontSize: 11, maxWidth: 140, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {s.program ?? '—'}
            </TableCell>
            <TableCell sx={{ fontSize: 11 }}>{fmtDate(s.logonTime)}</TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

// ─── Drawer ───────────────────────────────────────────────────────────────────

type DrawerTab = 'overview' | 'datafiles' | 'services' | 'sessions';

type Props = {
  pdb: Pdb | null;
  onClose: () => void;
};

export function PdbDrawer({ pdb, onClose }: Props) {
  const [tab, setTab] = useState<DrawerTab>('overview');

  return (
    <Drawer
      anchor="right"
      open={pdb != null}
      onClose={onClose}
      slotProps={{
        paper: {
          sx: {
            width: { xs: '100vw', sm: 560 },
            display: 'flex',
            flexDirection: 'column',
          },
        },
      }}
      aria-label={pdb ? `Details for PDB ${pdb.name}` : 'PDB details'}
    >
      {pdb && (
        <Box key={pdb.name} sx={{ display: 'contents' }}>
          {/* Header */}
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              px: 2.5,
              py: 2,
              borderBottom: '1px solid #eeeae4',
            }}
          >
            <Box>
              <Typography sx={{ fontSize: 16, fontWeight: 700, fontFamily: 'monospace' }}>
                {pdb.name}
              </Typography>
              <Typography color="text.secondary" sx={{ fontSize: 11 }}>
                CON_ID {pdb.conId} · {pdb.openMode}
                {pdb.restricted && ' · RESTRICTED'}
              </Typography>
            </Box>
            <IconButton size="small" onClick={onClose} aria-label="Close drawer">
              <X size={18} aria-hidden="true" />
            </IconButton>
          </Box>

          {/* Tabs */}
          <Tabs
            value={tab}
            onChange={(_, v) => setTab(v as DrawerTab)}
            sx={{
              borderBottom: '1px solid #eeeae4',
              px: 1,
              minHeight: 42,
              '& .MuiTab-root': { fontSize: 12, minHeight: 42, textTransform: 'none' },
              '& .Mui-selected': { color: '#c94735' },
              '& .MuiTabs-indicator': { bgcolor: '#c94735' },
            }}
          >
            <Tab value="overview" label="Overview" />
            <Tab value="datafiles" label="Datafiles / Tablespaces" />
            <Tab value="services" label="Services" />
            <Tab value="sessions" label="Sessions" />
          </Tabs>

          {/* Tab content */}
          <Box sx={{ flex: 1, overflow: 'auto' }}>
            {tab === 'overview' && <OverviewTab pdb={pdb} />}
            {tab === 'datafiles' && <DatafilesTab pdbName={pdb.name} />}
            {tab === 'services' && <ServicesTab pdbName={pdb.name} />}
            {tab === 'sessions' && <SessionsTab pdbName={pdb.name} />}
          </Box>

          {/* Footer */}
          <Box
            sx={{
              px: 2.5,
              py: 1.5,
              borderTop: '1px solid #eeeae4',
              display: 'flex',
              justifyContent: 'flex-end',
            }}
          >
            <Button
              onClick={onClose}
              sx={{ textTransform: 'none', color: '#62656c', fontSize: 12 }}
            >
              Close
            </Button>
          </Box>
        </Box>
      )}
    </Drawer>
  );
}
