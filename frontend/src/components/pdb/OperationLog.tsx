import { useOracleWorkspace } from '@/components/OracleWorkspaceContext';
import {
  Alert,
  Box,
  Button,
  Chip,
  Collapse,
  Paper,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import { ChevronDown, ChevronUp, ClipboardList } from 'lucide-react';
import { useEffect, useState } from 'react';
import { getOperationLog, type OperationLogEntry } from '@/graphql/pdbs';

type Props = {
  /** Bump this to trigger a refetch */
  refreshKey: number;
};

export function OperationLog({ refreshKey }: Props) {
  const {target:{serverId}}=useOracleWorkspace();
  const [open, setOpen] = useState(false);
  const [entries, setEntries] = useState<OperationLogEntry[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    let current = true;
    // setLoading in async callback avoids direct setState-in-effect lint warning
    const fetchLog = async () => {
      try {
        const data = await getOperationLog(50,serverId);
        if (current) { setEntries(data); setError(null); setLoading(false); }
      } catch (e: unknown) {
        if (current) { setError(e instanceof Error ? e.message : 'Failed to load log.'); setLoading(false); }
      }
    };
    fetchLog();
    return () => { current = false; };
  }, [open, refreshKey]);

  return (
    <Paper
      variant="outlined"
      sx={{ borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}
    >
      {/* Collapsible header */}
      <Button
        fullWidth
        onClick={() => setOpen((v) => !v)}
        endIcon={open ? <ChevronUp size={15} aria-hidden="true" /> : <ChevronDown size={15} aria-hidden="true" />}
        aria-expanded={open}
        aria-controls="operation-log-content"
        sx={{
          justifyContent: 'space-between',
          px: 2,
          py: 1.5,
          textTransform: 'none',
          color: '#252525',
          bgcolor: open ? '#faf9f7' : 'transparent',
          borderBottom: open ? '1px solid #eeeae4' : 'none',
          borderRadius: 0,
          '&:hover': { bgcolor: '#f7f6f3' },
        }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
          <ClipboardList size={15} aria-hidden="true" />
          <Typography sx={{ fontSize: 13, fontWeight: 600 }}>Operation log</Typography>
          {entries.length > 0 && (
            <Chip label={entries.length} size="small" sx={{ bgcolor: '#f0f0f0', fontSize: 10, height: 18 }} />
          )}
        </Box>
      </Button>

      <Collapse in={open} id="operation-log-content">
        {error && <Alert severity="error" sx={{ borderRadius: 0 }}>{error}</Alert>}

        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small" aria-label="Operation log">
            <TableHead>
              <TableRow sx={{ bgcolor: '#faf9f7' }}>
                {['Timestamp', 'User', 'Action', 'Target', 'Status', 'ORA- code'].map((h) => (
                  <TableCell
                    key={h}
                    sx={{ fontSize: 11, fontWeight: 600, color: '#687080', borderColor: '#eeeae4', whiteSpace: 'nowrap' }}
                  >
                    {h}
                  </TableCell>
                ))}
              </TableRow>
            </TableHead>
            <TableBody>
              {loading &&
                Array.from({ length: 3 }).map((_, i) => (
                  <TableRow key={i} aria-hidden="true">
                    {Array.from({ length: 6 }).map((__, j) => (
                      <TableCell key={j}><Skeleton variant="text" height={16} /></TableCell>
                    ))}
                  </TableRow>
                ))}
              {!loading && entries.length === 0 && !error && (
                <TableRow>
                  <TableCell colSpan={6} sx={{ textAlign: 'center', py: 3, color: '#8a8a8a', fontSize: 12 }}>
                    No operations recorded yet.
                  </TableCell>
                </TableRow>
              )}
              {!loading &&
                entries.map((entry) => (
                  <TableRow
                    key={entry.id}
                    sx={{ '&:last-child td': { border: 0 }, '& td': { borderColor: '#eeeae4' } }}
                  >
                    <TableCell sx={{ fontSize: 11, whiteSpace: 'nowrap' }}>
                      {new Date(entry.timestamp).toLocaleString()}
                    </TableCell>
                    <TableCell sx={{ fontSize: 12, fontFamily: 'monospace' }}>{entry.user}</TableCell>
                    <TableCell sx={{ fontSize: 12 }}>
                      <Chip
                        label={entry.action}
                        size="small"
                        sx={{ fontSize: 10, height: 20, bgcolor: '#f0f4ff', color: '#3a5bb8' }}
                      />
                    </TableCell>
                    <TableCell sx={{ fontSize: 12, fontFamily: 'monospace' }}>{entry.target}</TableCell>
                    <TableCell>
                      <Chip
                        label={entry.status}
                        size="small"
                        sx={{
                          fontSize: 10,
                          height: 20,
                          bgcolor: entry.status === 'SUCCESS' ? '#edf8f1' : '#fff3ef',
                          color: entry.status === 'SUCCESS' ? '#28734f' : '#c94735',
                        }}
                      />
                    </TableCell>
                    <TableCell sx={{ fontSize: 11, color: '#c94735', fontFamily: 'monospace' }}>
                      {entry.errorCode ?? '—'}
                    </TableCell>
                  </TableRow>
                ))}
            </TableBody>
          </Table>
        </Box>
      </Collapse>
    </Paper>
  );
}
