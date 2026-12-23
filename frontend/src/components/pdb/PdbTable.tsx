import {
  Alert,
  Box,
  Chip,
  Paper,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TableSortLabel,
  Tooltip,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { type Pdb } from '@/graphql/pdbs';
import type { UserRole } from '@/hooks/useRole';
import type { PdbFilter } from './PdbToolbar';
import { PdbRowActions, type PdbAction } from './PdbRowActions';

// ─── Helpers ──────────────────────────────────────────────────────────────────

function formatBytes(bytes: number | null): string {
  if (bytes == null) return '—';
  const gb = bytes / (1024 ** 3);
  if (gb >= 1) return `${gb.toFixed(1)} GB`;
  const mb = bytes / (1024 ** 2);
  return `${mb.toFixed(0)} MB`;
}

function formatDate(iso: string | null): string {
  if (!iso) return '—';
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

const OPEN_MODE_COLORS: Record<string, { bg: string; text: string }> = {
  READ_WRITE: { bg: '#edf8f1', text: '#28734f' },
  READ_ONLY:  { bg: '#f0f4ff', text: '#3a5bb8' },
  MOUNTED:    { bg: '#faf6e9', text: '#806a1e' },
  MIGRATE:    { bg: '#f7f0ff', text: '#6b3fa0' },
};

function OpenModeChip({ mode }: { mode: string }) {
  const colors = OPEN_MODE_COLORS[mode] ?? { bg: '#f3f3f3', text: '#555' };
  const labels: Record<string, string> = {
    READ_WRITE: 'R/W',
    READ_ONLY:  'R/O',
    MOUNTED:    'Mounted',
    MIGRATE:    'Migrate',
  };
  return (
    <Chip
      label={labels[mode] ?? mode}
      size="small"
      sx={{
        bgcolor: colors.bg,
        color: colors.text,
        border: `1px solid ${colors.text}22`,
        fontSize: 10,
        fontWeight: 600,
        height: 20,
      }}
    />
  );
}

// ─── Sorting ──────────────────────────────────────────────────────────────────

type SortKey = 'name' | 'conId' | 'openMode' | 'sizeBytes' | 'createdAt';
type SortDir = 'asc' | 'desc';

function sortPdbs(pdbs: Pdb[], key: SortKey, dir: SortDir): Pdb[] {
  return [...pdbs].sort((a, b) => {
    const av = a[key] ?? '';
    const bv = b[key] ?? '';
    if (av === bv) return 0;
    const cmp = av < bv ? -1 : 1;
    return dir === 'asc' ? cmp : -cmp;
  });
}

function applyFilter(pdbs: Pdb[], filter: PdbFilter): Pdb[] {
  return pdbs.filter((p) => {
    if (filter.search && !p.name.toLowerCase().includes(filter.search.toLowerCase())) return false;
    if (filter.openMode && p.openMode !== filter.openMode) return false;
    return true;
  });
}

// ─── Skeleton rows ────────────────────────────────────────────────────────────

function TableSkeleton() {
  return (
    <>
      {Array.from({ length: 5 }).map((_, i) => (
        <TableRow key={i} aria-hidden="true">
          {Array.from({ length: 8 }).map((__, j) => (
            <TableCell key={j}><Skeleton variant="text" height={18} /></TableCell>
          ))}
        </TableRow>
      ))}
    </>
  );
}

// ─── Main component ───────────────────────────────────────────────────────────

type Props = {
  pdbs: Pdb[];
  loading: boolean;
  error: string | null;
  filter: PdbFilter;
  role: UserRole;
  runningJobs: Record<string, boolean>; // pdb name → running
  onAction: (pdb: Pdb, action: PdbAction) => void;
  onRowClick: (pdb: Pdb) => void;
};

export function PdbTable({
  pdbs,
  loading,
  error,
  filter,
  role,
  runningJobs,
  onAction,
  onRowClick,
}: Props) {
  const [sortKey, setSortKey] = useState<SortKey>('conId');
  const [sortDir, setSortDir] = useState<SortDir>('asc');

  function handleSort(key: SortKey) {
    if (sortKey === key) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortKey(key);
      setSortDir('asc');
    }
  }

  const filtered = applyFilter(pdbs, filter);
  const sorted = sortPdbs(filtered, sortKey, sortDir);

  return (
    <Paper variant="outlined" sx={{ borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}>
      {error && (
        <Alert severity="error" sx={{ borderRadius: 0 }}>
          <strong>PDB list unavailable:</strong> {error}
        </Alert>
      )}
      <Table size="small" aria-label="Pluggable databases">
        <TableHead>
          <TableRow sx={{ bgcolor: '#faf9f7' }}>
            {(
              [
                { key: 'name', label: 'Name' },
                { key: 'conId', label: 'CON_ID' },
                { key: 'openMode', label: 'Open mode' },
              ] as { key: SortKey; label: string }[]
            ).map(({ key, label }) => (
              <TableCell key={key} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
                <TableSortLabel
                  active={sortKey === key}
                  direction={sortKey === key ? sortDir : 'asc'}
                  onClick={() => handleSort(key)}
                >
                  {label}
                </TableSortLabel>
              </TableCell>
            ))}
            <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
              Restricted
            </TableCell>
            {(
              [
                { key: 'sizeBytes', label: 'Size' },
                { key: 'createdAt', label: 'Created' },
              ] as { key: SortKey; label: string }[]
            ).map(({ key, label }) => (
              <TableCell key={key} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
                <TableSortLabel
                  active={sortKey === key}
                  direction={sortKey === key ? sortDir : 'asc'}
                  onClick={() => handleSort(key)}
                >
                  {label}
                </TableSortLabel>
              </TableCell>
            ))}
            <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
              Saved state
            </TableCell>
            <TableCell sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4' }}>
              Actions
            </TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {loading && <TableSkeleton />}
          {!loading && sorted.length === 0 && !error && (
            <TableRow>
              <TableCell colSpan={8} sx={{ textAlign: 'center', py: 4, color: '#8a8a8a', fontSize: 13 }}>
                No PDBs match the current filter.
              </TableCell>
            </TableRow>
          )}
          {!loading &&
            sorted.map((pdb) => {
              const isRunning = !!runningJobs[pdb.name];
              const isSystem = pdb.name === 'CDB$ROOT' || pdb.name === 'PDB$SEED';
              return (
                <TableRow
                  key={pdb.name}
                  hover
                  tabIndex={0}
                  onClick={() => onRowClick(pdb)}
                  onKeyDown={(event) => {
                    if (event.key === 'Enter' || event.key === ' ') {
                      event.preventDefault();
                      onRowClick(pdb);
                    }
                  }}
                  sx={{
                    cursor: 'pointer',
                    opacity: isRunning ? 0.7 : 1,
                    '&:last-child td': { border: 0 },
                    '& td': { borderColor: '#eeeae4' },
                    ...(isSystem ? { bgcolor: '#fafaf9' } : {}),
                  }}
                  aria-label={`PDB ${pdb.name}`}
                >
                  <TableCell sx={{ fontSize: 12, fontFamily: 'monospace', fontWeight: isSystem ? 500 : 400 }}>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                      {pdb.name}
                      {pdb.activeSessions != null && pdb.activeSessions > 0 && !isSystem && (
                        <Tooltip title={`${pdb.activeSessions} active session${pdb.activeSessions > 1 ? 's' : ''}`}>
                          <Box
                            component="span"
                            sx={{
                              display: 'inline-flex',
                              alignItems: 'center',
                              justifyContent: 'center',
                              width: 18,
                              height: 18,
                              borderRadius: '50%',
                              bgcolor: '#fff3ef',
                              color: '#c94735',
                              fontSize: 9,
                              fontWeight: 700,
                              border: '1px solid #f6ded7',
                              cursor: 'default',
                            }}
                            aria-label={`${pdb.activeSessions} active sessions`}
                          >
                            {pdb.activeSessions}
                          </Box>
                        </Tooltip>
                      )}
                    </Box>
                  </TableCell>
                  <TableCell sx={{ fontSize: 12, color: '#687080' }}>{pdb.conId}</TableCell>
                  <TableCell>
                    <OpenModeChip mode={pdb.openMode} />
                  </TableCell>
                  <TableCell sx={{ fontSize: 12 }}>
                    {pdb.restricted ? (
                      <Typography component="span" sx={{ fontSize: 11, color: '#c94735', fontWeight: 600 }}>
                        Yes
                      </Typography>
                    ) : (
                      <Typography component="span" sx={{ fontSize: 11, color: '#687080' }}>
                        No
                      </Typography>
                    )}
                  </TableCell>
                  <TableCell sx={{ fontSize: 12, color: '#687080' }}>{formatBytes(pdb.sizeBytes)}</TableCell>
                  <TableCell sx={{ fontSize: 12, color: '#687080' }}>{formatDate(pdb.createdAt)}</TableCell>
                  <TableCell sx={{ fontSize: 12, color: '#687080' }}>{pdb.savedState ?? '—'}</TableCell>
                  <TableCell
                    onClick={(e) => e.stopPropagation()}
                    sx={{ pr: 1 }}
                  >
                    <PdbRowActions
                      pdb={pdb}
                      role={role}
                      isRunning={isRunning}
                      onAction={(action) => onAction(pdb, action)}
                    />
                  </TableCell>
                </TableRow>
              );
            })}
        </TableBody>
      </Table>
    </Paper>
  );
}

// end of file
