import { Alert, Box, Paper, Skeleton, Tooltip, Typography } from '@mui/material';
import {
  Activity,
  Archive,
  Clock,
  Database,
  Layers,
  Lock,
  Server,
  ShieldCheck,
  Type,
  AlertTriangle,
} from 'lucide-react';
import type { CdbInfo, Pdb } from '@/graphql/pdbs';

// ─── Helpers ──────────────────────────────────────────────────────────────────

function formatUptime(seconds: number): string {
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3_600);
  const mins = Math.floor((seconds % 3_600) / 60);
  if (days > 0) return `${days}d ${hours}h`;
  if (hours > 0) return `${hours}h ${mins}m`;
  return `${mins}m`;
}

// ─── Single metric card ───────────────────────────────────────────────────────

function MetricCard({
  icon: Icon,
  label,
  value,
  detail,
  warn,
}: {
  icon: React.ElementType;
  label: string;
  value: string;
  detail?: string;
  warn?: boolean;
}) {
  return (
    <Paper
      variant="outlined"
      sx={{ p: 1.75, borderColor: '#e8e5df', borderRadius: 2, minWidth: 0 }}
    >
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: '#85858b' }}>
        <Typography color="text.secondary" sx={{ fontSize: 11 }}>
          {label}
        </Typography>
        <Icon size={14} aria-hidden="true" />
      </Box>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, mt: 1 }}>
        <Typography sx={{ fontSize: 18, fontWeight: 600, lineHeight: 1.2, color: '#252525' }}>
          {value}
        </Typography>
        {warn && (
          <Tooltip title="NOARCHIVELOG mode — database recovery may be limited">
            <AlertTriangle size={14} color="#c94735" aria-label="Warning" />
          </Tooltip>
        )}
      </Box>
      {detail && (
        <Typography color="text.secondary" sx={{ mt: 0.5, fontSize: 10 }}>
          {detail}
        </Typography>
      )}
    </Paper>
  );
}

// ─── Skeleton strip ───────────────────────────────────────────────────────────

function OverviewSkeleton() {
  return (
    <Box
      sx={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))',
        gap: 1.5,
      }}
      aria-label="Loading CDB overview"
      aria-busy="true"
    >
      {Array.from({ length: 9 }).map((_, i) => (
        <Paper
          key={i}
          variant="outlined"
          sx={{ p: 1.75, borderColor: '#e8e5df', borderRadius: 2 }}
          aria-hidden="true"
        >
          <Skeleton variant="text" width="60%" height={14} />
          <Skeleton variant="text" width="80%" height={22} sx={{ mt: 0.75 }} />
          <Skeleton variant="text" width="50%" height={12} sx={{ mt: 0.5 }} />
        </Paper>
      ))}
    </Box>
  );
}

// ─── Main component ───────────────────────────────────────────────────────────

type Props = {
  cdbInfo: CdbInfo | null;
  cdbLoading: boolean;
  cdbError: string | null;
  pdbs: Pdb[];
  onRetry?: () => void;
};

export function CdbOverview({ cdbInfo, cdbLoading, cdbError, pdbs }: Props) {
  if (cdbLoading) return <OverviewSkeleton />;

  if (cdbError) {
    return (
      <Alert severity="error" sx={{ mb: 0 }}>
        <strong>CDB info unavailable:</strong> {cdbError}
      </Alert>
    );
  }

  if (!cdbInfo) {
    return (
      <Alert severity="info" sx={{ mb: 0 }}>
        CDB information is not available from the backend.
      </Alert>
    );
  }

  const totalPdbs = pdbs.filter((p) => p.name !== 'CDB$ROOT').length;
  const openPdbs = pdbs.filter(
    (p) => p.name !== 'CDB$ROOT' && (p.openMode === 'READ_WRITE' || p.openMode === 'READ_ONLY'),
  ).length;
  const mountedPdbs = pdbs.filter((p) => p.name !== 'CDB$ROOT' && p.openMode === 'MOUNTED').length;
  const restrictedPdbs = pdbs.filter((p) => p.name !== 'CDB$ROOT' && p.restricted).length;

  return (
    <Box
      sx={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))',
        gap: 1.5,
      }}
      aria-label="CDB overview metrics"
    >
      <MetricCard icon={Database} label="CDB name" value={cdbInfo.name} detail={`Host: ${cdbInfo.host}`} />
      <MetricCard icon={Server} label="Version" value={cdbInfo.version} detail={cdbInfo.role} />
      <MetricCard
        icon={Activity}
        label="Instance status"
        value={cdbInfo.status}
        detail={`Open mode: ${cdbInfo.openMode}`}
      />
      <MetricCard
        icon={Archive}
        label="Log mode"
        value={cdbInfo.logMode}
        warn={cdbInfo.logMode === 'NOARCHIVELOG'}
        detail={cdbInfo.logMode === 'NOARCHIVELOG' ? 'Recovery limited' : undefined}
      />
      <MetricCard icon={ShieldCheck} label="DB role" value={cdbInfo.role} />
      <MetricCard icon={Type} label="Character set" value={cdbInfo.charset} />
      <MetricCard icon={Clock} label="Uptime" value={formatUptime(cdbInfo.uptimeSeconds)} />
      <MetricCard
        icon={Layers}
        label="PDBs (open / total)"
        value={`${openPdbs} / ${totalPdbs}`}
        detail={`Mounted: ${mountedPdbs}`}
      />
      <MetricCard
        icon={Lock}
        label="Restricted"
        value={String(restrictedPdbs)}
        detail="PDBs in restricted mode"
      />
    </Box>
  );
}
