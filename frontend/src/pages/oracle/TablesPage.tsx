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
import { Plus, RefreshCw, Table2, X } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { listServers, type Server as OracleServer } from '@/graphql/servers';
import { listTables, type SchemaTable } from '@/graphql/tables';
import { createOracleTable, type TableColumnInput } from '@/graphql/administration';

const tableColumnTypes = ['NUMBER', 'VARCHAR2(255)', 'DATE', 'TIMESTAMP', 'CLOB'];
const isOracleId = (v: string) => /^[A-Za-z][A-Za-z0-9_]{0,29}$/.test(v);

export default function TablesPage() {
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
