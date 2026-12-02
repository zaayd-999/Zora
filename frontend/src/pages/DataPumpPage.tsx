import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Snackbar,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import {
  Archive,
  ArrowDownToLine,
  ArrowUpFromLine,
  Check,
  Database,
  FolderPlus,
  RefreshCw,
  Square,
  Trash2,
} from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  createDataPumpDirectory,
  dropDataPumpDirectory,
  getDataPumpJobStatus,
  listDataPumpDirectories,
  listDataPumpJobs,
  previewDataPumpExport,
  previewDataPumpImport,
  startDataPumpExport,
  startDataPumpImport,
  stopDataPumpJob,
  type DataPumpDirectory,
  type DataPumpExportInput,
  type DataPumpImportInput,
  type DataPumpJob,
  type DataPumpJobStatus,
} from '@/graphql/dataPump';
import { listServers, type Server } from '@/graphql/servers';

type Operation = 'export' | 'import';
type PendingOperation =
  | { kind: 'export'; input: DataPumpExportInput; sql: string }
  | { kind: 'import'; input: DataPumpImportInput; sql: string };

const fieldSx = { '& .MuiInputBase-root': { bgcolor: 'white' } };
const buttonSx = { textTransform: 'none' as const };

function splitList(value: string): string[] | undefined {
  const items = value.split(/[,\n]/).map((item) => item.trim()).filter(Boolean);
  return items.length > 0 ? items : undefined;
}

function retainDirectorySelection(current: string, directories: DataPumpDirectory[]): string {
  return directories.some((directory) => directory.directoryName === current)
    ? current
    : directories[0]?.directoryName ?? '';
}

function parseRemaps(value: string) {
  return value.split('\n').map((line) => line.trim()).filter(Boolean).map((line) => {
    const [from, to, ...extra] = line.split('->').map((part) => part.trim());
    if (!from || !to || extra.length > 0) {
      throw new Error(`Invalid schema mapping "${line}". Use SOURCE -> TARGET.`);
    }
    return { from, to };
  });
}

function statusColor(state: string): 'success' | 'error' | 'warning' | 'default' {
  const normalized = state.toUpperCase();
  if (['EXECUTING', 'DEFINING', 'UNDEFINED', 'IDLING', 'NOT RUNNING', 'COMPLETING', 'STOP PENDING'].includes(normalized)) return 'warning';
  if (normalized === 'COMPLETED') return 'success';
  if (normalized === 'FAILED') return 'error';
  return 'default';
}

export default function DataPumpPage() {
  const [directories, setDirectories] = useState<DataPumpDirectory[]>([]);
  const [jobs, setJobs] = useState<DataPumpJob[]>([]);
  const [server, setServer] = useState<Server | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [operation, setOperation] = useState<Operation>('export');
  const [pendingOperation, setPendingOperation] = useState<PendingOperation | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [directoryName, setDirectoryName] = useState('');
  const [directoryPath, setDirectoryPath] = useState('');
  const [directoryBusy, setDirectoryBusy] = useState(false);
  const [directoryToDrop, setDirectoryToDrop] = useState<string | null>(null);
  const [jobToStop, setJobToStop] = useState<string | null>(null);
  const [status, setStatus] = useState<DataPumpJobStatus | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [statusLoading, setStatusLoading] = useState(false);
  const [exportForm, setExportForm] = useState({
    jobName: '', mode: 'SCHEMA', directoryName: '', dumpFileName: '', logFileName: '',
    schemas: '', tables: '', parallelism: '',
  });
  const [importForm, setImportForm] = useState({
    jobName: '', directoryName: '', dumpFileName: '', logFileName: '',
    schemas: '', remapSchema: '', parallelism: '',
  });

  const refresh = useCallback(async () => {
    try {
      const [nextDirectories, nextJobs, servers] = await Promise.all([
        listDataPumpDirectories(),
        listDataPumpJobs(),
        listServers(),
      ]);
      setDirectories(nextDirectories);
      setJobs(nextJobs);
      setServer(servers[0] ?? null);
      setLoadError(null);
      setExportForm((current) => ({ ...current, directoryName: retainDirectorySelection(current.directoryName, nextDirectories) }));
      setImportForm((current) => ({ ...current, directoryName: retainDirectorySelection(current.directoryName, nextDirectories) }));
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : 'Could not load Data Pump information.');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    let current = true;
    Promise.all([listDataPumpDirectories(), listDataPumpJobs(), listServers()])
      .then(([nextDirectories, nextJobs, servers]) => {
        if (!current) return;
        setDirectories(nextDirectories);
        setJobs(nextJobs);
        setServer(servers[0] ?? null);
        setExportForm((form) => ({ ...form, directoryName: retainDirectorySelection(form.directoryName, nextDirectories) }));
        setImportForm((form) => ({ ...form, directoryName: retainDirectorySelection(form.directoryName, nextDirectories) }));
      })
      .catch((error: unknown) => {
        if (current) setLoadError(error instanceof Error ? error.message : 'Could not load Data Pump information.');
      })
      .finally(() => {
        if (current) setLoading(false);
      });
    return () => {
      current = false;
    };
  }, []);

  const handleOperationSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setActionError(null);
    setSubmitting(true);
    try {
      if (operation === 'export') {
        const input: DataPumpExportInput = {
          jobName: exportForm.jobName.trim(),
          mode: exportForm.mode,
          directoryName: exportForm.directoryName,
          dumpFileName: exportForm.dumpFileName.trim(),
          logFileName: exportForm.logFileName.trim(),
          schemas: splitList(exportForm.schemas),
          tables: splitList(exportForm.tables),
          parallelism: exportForm.parallelism ? Number(exportForm.parallelism) : undefined,
        };
        const sql = await previewDataPumpExport(input);
        setPendingOperation({ kind: 'export', input, sql });
      } else {
        const input: DataPumpImportInput = {
          jobName: importForm.jobName.trim(),
          directoryName: importForm.directoryName,
          dumpFileName: importForm.dumpFileName.trim(),
          logFileName: importForm.logFileName.trim(),
          schemas: splitList(importForm.schemas),
          remapSchema: parseRemaps(importForm.remapSchema),
          parallelism: importForm.parallelism ? Number(importForm.parallelism) : undefined,
        };
        const sql = await previewDataPumpImport(input);
        setPendingOperation({ kind: 'import', input, sql });
      }
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Could not prepare the Data Pump operation.');
    } finally {
      setSubmitting(false);
    }
  };

  const confirmOperation = async () => {
    if (!pendingOperation) return;
    setSubmitting(true);
    setActionError(null);
    try {
      const job = pendingOperation.kind === 'export'
        ? await startDataPumpExport(pendingOperation.input)
        : await startDataPumpImport(pendingOperation.input);
      if (job.state.toUpperCase() === 'FAILED') {
        setActionError(job.errorMessage ?? 'The Data Pump job failed to start.');
        return;
      }
      setPendingOperation(null);
      setNotice(`${job.operation} job ${job.jobName} started.`);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Could not start the Data Pump job.');
    } finally {
      setSubmitting(false);
    }
  };

  const createDirectory = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setDirectoryBusy(true);
    setActionError(null);
    try {
      const created = await createDataPumpDirectory(directoryName.trim(), directoryPath.trim());
      setDirectoryName('');
      setDirectoryPath('');
      setNotice(`Directory ${created.directoryName} created.`);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Could not create the directory.');
    } finally {
      setDirectoryBusy(false);
    }
  };

  const confirmDropDirectory = async () => {
    if (!directoryToDrop) return;
    setDirectoryBusy(true);
    setActionError(null);
    try {
      await dropDataPumpDirectory(directoryToDrop);
      setNotice(`Directory ${directoryToDrop} dropped.`);
      setDirectoryToDrop(null);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Could not drop the directory.');
    } finally {
      setDirectoryBusy(false);
    }
  };

  const confirmStopJob = async () => {
    if (!jobToStop) return;
    setSubmitting(true);
    setActionError(null);
    try {
      await stopDataPumpJob(jobToStop);
      setNotice(`Stop requested for job ${jobToStop}.`);
      setJobToStop(null);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Could not stop the Data Pump job.');
    } finally {
      setSubmitting(false);
    }
  };

  const checkJobStatus = async (jobName: string) => {
    setStatusLoading(true);
    setStatusError(null);
    setStatus(null);
    try {
      const jobStatus = await getDataPumpJobStatus(jobName);
      if (!jobStatus) throw new Error(`Status is unavailable for job ${jobName}.`);
      setStatus(jobStatus);
    } catch (error) {
      setStatusError(error instanceof Error ? error.message : 'Could not load job status.');
    } finally {
      setStatusLoading(false);
    }
  };

  const renderDirectorySelect = (kind: Operation) => (
    <FormControl required sx={fieldSx}>
      <InputLabel id={`${kind}-directory-label`}>Oracle directory</InputLabel>
      <Select
        labelId={`${kind}-directory-label`}
        label="Oracle directory"
        value={kind === 'export' ? exportForm.directoryName : importForm.directoryName}
        onChange={(event) => kind === 'export'
          ? setExportForm({ ...exportForm, directoryName: event.target.value })
          : setImportForm({ ...importForm, directoryName: event.target.value })}
      >
        {directories.map((directory) => (
          <MenuItem key={directory.directoryName} value={directory.directoryName}>
            {directory.directoryName} — {directory.directoryPath}
          </MenuItem>
        ))}
      </Select>
    </FormControl>
  );

  const renderOperationForm = () => operation === 'export' ? (
    <Box component="form" onSubmit={(event: FormEvent<HTMLFormElement>) => void handleOperationSubmit(event)}>
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 1.5 }}>
        <TextField required label="Job name" value={exportForm.jobName} onChange={(e) => setExportForm({ ...exportForm, jobName: e.target.value })} sx={fieldSx} />
        <FormControl required sx={fieldSx}>
          <InputLabel id="export-mode-label">Export mode</InputLabel>
          <Select labelId="export-mode-label" label="Export mode" value={exportForm.mode} onChange={(e) => setExportForm({ ...exportForm, mode: e.target.value })}>
            {['FULL', 'SCHEMA', 'TABLE', 'TABLESPACE'].map((mode) => <MenuItem key={mode} value={mode}>{mode}</MenuItem>)}
          </Select>
        </FormControl>
        {renderDirectorySelect('export')}
        <TextField required label="Dump file name" value={exportForm.dumpFileName} onChange={(e) => setExportForm({ ...exportForm, dumpFileName: e.target.value })} placeholder="backup.dmp" sx={fieldSx} />
        <TextField required label="Log file name" value={exportForm.logFileName} onChange={(e) => setExportForm({ ...exportForm, logFileName: e.target.value })} placeholder="export.log" sx={fieldSx} />
        <TextField label="Parallelism" type="number" slotProps={{ htmlInput: { min: 1 } }} value={exportForm.parallelism} onChange={(e) => setExportForm({ ...exportForm, parallelism: e.target.value })} sx={fieldSx} />
        <TextField label="Schemas" value={exportForm.schemas} onChange={(e) => setExportForm({ ...exportForm, schemas: e.target.value })} helperText="Optional; comma or newline separated." sx={fieldSx} />
        <TextField label="Tables" value={exportForm.tables} onChange={(e) => setExportForm({ ...exportForm, tables: e.target.value })} helperText="Optional; comma or newline separated." sx={fieldSx} />
      </Box>
      <Button type="submit" variant="contained" disabled={submitting || directories.length === 0} startIcon={submitting ? <CircularProgress size={15} color="inherit" /> : <ArrowUpFromLine size={16} />} sx={{ ...buttonSx, mt: 2, bgcolor: '#c94735', '&:hover': { bgcolor: '#a93d30' } }}>
        Review export
      </Button>
      {directories.length === 0 && <Typography color="text.secondary" sx={{ fontSize: 12, mt: 1 }}>Create an Oracle directory before starting an export.</Typography>}
    </Box>
  ) : (
    <Box component="form" onSubmit={(event: FormEvent<HTMLFormElement>) => void handleOperationSubmit(event)}>
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 1.5 }}>
        <TextField required label="Job name" value={importForm.jobName} onChange={(e) => setImportForm({ ...importForm, jobName: e.target.value })} sx={fieldSx} />
        {renderDirectorySelect('import')}
        <TextField required label="Dump file name" value={importForm.dumpFileName} onChange={(e) => setImportForm({ ...importForm, dumpFileName: e.target.value })} placeholder="backup.dmp" sx={fieldSx} />
        <TextField required label="Log file name" value={importForm.logFileName} onChange={(e) => setImportForm({ ...importForm, logFileName: e.target.value })} placeholder="import.log" sx={fieldSx} />
        <TextField label="Parallelism" type="number" slotProps={{ htmlInput: { min: 1 } }} value={importForm.parallelism} onChange={(e) => setImportForm({ ...importForm, parallelism: e.target.value })} sx={fieldSx} />
        <TextField label="Schemas" value={importForm.schemas} onChange={(e) => setImportForm({ ...importForm, schemas: e.target.value })} helperText="Optional; comma or newline separated." sx={fieldSx} />
        <TextField label="Schema remapping" value={importForm.remapSchema} onChange={(e) => setImportForm({ ...importForm, remapSchema: e.target.value })} multiline minRows={2} placeholder="OLD_SCHEMA -> NEW_SCHEMA" helperText="Optional; one SOURCE -> TARGET mapping per line." sx={fieldSx} />
      </Box>
      <Button type="submit" variant="contained" disabled={submitting || directories.length === 0} startIcon={submitting ? <CircularProgress size={15} color="inherit" /> : <ArrowDownToLine size={16} />} sx={{ ...buttonSx, mt: 2, bgcolor: '#c94735', '&:hover': { bgcolor: '#a93d30' } }}>
        Review import
      </Button>
      {directories.length === 0 && <Typography color="text.secondary" sx={{ fontSize: 12, mt: 1 }}>Create an Oracle directory before starting an import.</Typography>}
    </Box>
  );

  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, px: { xs: 2, md: 3 }, py: 2.5, color: '#202124' }}>
      <Box sx={{ maxWidth: 1380, mx: 'auto', display: 'flex', flexDirection: 'column', gap: 2.5 }}>
        <Box>
          <Typography color="text.secondary" sx={{ fontSize: 13 }}>Oracle workspace / Backup &amp; Recovery / Data Pump</Typography>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1, mt: 0.5 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
              <Box sx={{ width: 36, height: 36, display: 'grid', placeItems: 'center', color: '#bd4937', bgcolor: '#fff0eb', borderRadius: 1.5 }}>
                <Archive size={18} />
              </Box>
              <Typography component="h1" sx={{ fontSize: 24, fontWeight: 700 }}>Data Pump</Typography>
            </Box>
            <Button
              variant="outlined"
              onClick={async () => {
                setRefreshing(true);
                await refresh();
                setRefreshing(false);
              }}
              disabled={refreshing}
              startIcon={refreshing ? <CircularProgress size={14} /> : <RefreshCw size={15} />}
              sx={buttonSx}
            >
              Refresh
            </Button>
          </Box>
          <Typography color="text.secondary" sx={{ fontSize: 13, mt: 0.5 }}>
            Create Oracle Data Pump exports and imports, manage Oracle directories, and monitor active jobs.
          </Typography>
        </Box>

        <Alert severity={server ? 'info' : 'warning'} icon={<Database size={18} />}>
          {server
            ? <>Connected service: <strong>{server.name}</strong> ({server.host}:{server.port ?? 1521}). The Data Pump service uses the first registered Oracle connection.</>
            : 'Add an Oracle server before using Data Pump. The backend requires a registered database connection.'}
        </Alert>
        {loadError && <Alert severity="error">{loadError}</Alert>}
        {actionError && <Alert severity="error" onClose={() => setActionError(null)}>{actionError}</Alert>}

        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', xl: 'minmax(0, 1.5fr) minmax(340px, 0.85fr)' }, gap: 2.5, alignItems: 'start' }}>
          <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, borderColor: '#e8e5df', borderRadius: 2 }}>
            <Typography component="h2" sx={{ fontSize: 17, fontWeight: 700, mb: 0.5 }}>Data Pump operation</Typography>
            <Typography color="text.secondary" sx={{ fontSize: 13, mb: 2 }}>Review the generated operation preview before starting the database job.</Typography>
            <Box role="tablist" aria-label="Data Pump operation type" sx={{ display: 'flex', gap: 1, mb: 2 }}>
              {(['export', 'import'] as const).map((kind) => (
                <Button key={kind} role="tab" aria-selected={operation === kind} onClick={() => { setOperation(kind); setActionError(null); }}
                  startIcon={kind === 'export' ? <ArrowUpFromLine size={16} /> : <ArrowDownToLine size={16} />}
                  sx={{ ...buttonSx, color: operation === kind ? '#bd4937' : '#62656c', bgcolor: operation === kind ? '#fff0eb' : 'transparent' }}>
                  {kind === 'export' ? 'Export' : 'Import'}
                </Button>
              ))}
            </Box>
            {renderOperationForm()}
          </Paper>

          <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, borderColor: '#e8e5df', borderRadius: 2 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.5 }}>
              <Database size={18} color="#bd4937" />
              <Typography component="h2" sx={{ fontSize: 17, fontWeight: 700 }}>Oracle directories</Typography>
            </Box>
            <Typography color="text.secondary" sx={{ fontSize: 13, mb: 2 }}>Manage database directory objects used by Data Pump.</Typography>
            <Box component="form" onSubmit={(event: FormEvent<HTMLFormElement>) => void createDirectory(event)} sx={{ display: 'grid', gap: 1.25, mb: 2 }}>
              <TextField required size="small" label="Directory name" value={directoryName} onChange={(e) => setDirectoryName(e.target.value)} sx={fieldSx} />
              <TextField required size="small" label="Filesystem path" value={directoryPath} onChange={(e) => setDirectoryPath(e.target.value)} placeholder="/u01/app/oracle/dpump" sx={fieldSx} />
              <Button type="submit" variant="outlined" disabled={directoryBusy} startIcon={directoryBusy ? <CircularProgress size={14} /> : <FolderPlus size={15} />} sx={buttonSx}>Create directory</Button>
            </Box>
            {loading ? <CircularProgress size={20} /> : directories.length === 0 ? (
              <Typography color="text.secondary" sx={{ fontSize: 13, py: 1 }}>No Oracle directories found.</Typography>
            ) : (
              <Box sx={{ display: 'grid', gap: 1 }}>
                {directories.map((directory) => (
                  <Box key={directory.directoryName} sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1, p: 1.25, border: '1px solid #eeeae4', borderRadius: 1.5 }}>
                    <Box sx={{ minWidth: 0 }}>
                      <Typography sx={{ fontSize: 13, fontWeight: 600 }}>{directory.directoryName}</Typography>
                      <Typography color="text.secondary" sx={{ fontSize: 11, overflowWrap: 'anywhere' }}>{directory.directoryPath} · {directory.owner}</Typography>
                    </Box>
                    <Button color="error" aria-label={`Drop directory ${directory.directoryName}`} onClick={() => setDirectoryToDrop(directory.directoryName)} sx={{ minWidth: 36, ...buttonSx }}><Trash2 size={15} /></Button>
                  </Box>
                ))}
              </Box>
            )}
          </Paper>
        </Box>

        <Paper variant="outlined" sx={{ borderColor: '#e8e5df', borderRadius: 2, overflow: 'hidden' }}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1, p: 2, borderBottom: '1px solid #eeeae4' }}>
            <Box>
              <Typography component="h2" sx={{ fontSize: 17, fontWeight: 700 }}>Active Data Pump jobs</Typography>
              <Typography color="text.secondary" sx={{ fontSize: 12 }}>Jobs currently visible in Oracle&apos;s DBA_DATAPUMP_JOBS view.</Typography>
            </Box>
            <Chip size="small" label={jobs.length} />
          </Box>
          {loading ? <Box sx={{ display: 'flex', justifyContent: 'center', p: 3 }}><CircularProgress size={22} /></Box> : (
            <Box sx={{ overflowX: 'auto' }}>
              <Table size="small" aria-label="Active Data Pump jobs">
                <TableHead><TableRow sx={{ bgcolor: '#faf9f7' }}>
                  {['Job', 'Operation', 'Mode', 'State', 'Owner', 'Actions'].map((heading) => <TableCell key={heading} sx={{ fontSize: 11, fontWeight: 600, color: '#687080', whiteSpace: 'nowrap' }}>{heading}</TableCell>)}
                </TableRow></TableHead>
                <TableBody>
                  {jobs.length === 0 ? (
                    <TableRow><TableCell colSpan={6} sx={{ textAlign: 'center', py: 4 }}>
                      <Archive size={22} color="#8a8a8a" />
                      <Typography color="text.secondary" sx={{ fontSize: 13, mt: 0.75 }}>No active Data Pump jobs.</Typography>
                    </TableCell></TableRow>
                  ) : jobs.map((job) => (
                    <TableRow key={`${job.jobName}-${job.jobId}`} sx={{ '&:last-child td': { border: 0 } }}>
                      <TableCell sx={{ fontSize: 12, fontFamily: 'monospace' }}>{job.jobName}</TableCell>
                      <TableCell sx={{ fontSize: 12 }}>{job.operation}</TableCell>
                      <TableCell sx={{ fontSize: 12 }}>{job.jobMode}</TableCell>
                      <TableCell><Chip size="small" label={job.state} color={statusColor(job.state)} sx={{ height: 21, fontSize: 10 }} /></TableCell>
                      <TableCell sx={{ fontSize: 12 }}>{job.owner ?? '—'}</TableCell>
                      <TableCell>
                        <Box sx={{ display: 'flex', gap: 0.5 }}>
                          <Button size="small" onClick={() => void checkJobStatus(job.jobName)} sx={buttonSx}>Status</Button>
                          <Button size="small" color="error" onClick={() => setJobToStop(job.jobName)} startIcon={<Square size={13} />} sx={buttonSx}>Stop</Button>
                        </Box>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </Box>
          )}
        </Paper>
      </Box>

      <Dialog open={pendingOperation !== null} onClose={() => { if (!submitting) { setPendingOperation(null); setActionError(null); } }} fullWidth maxWidth="md">
        <DialogTitle>Review {pendingOperation?.kind ?? 'Data Pump'} operation</DialogTitle>
        <DialogContent>
          <Typography color="text.secondary" sx={{ fontSize: 13, mb: 1.25 }}>Confirm the operation details before sending this request to Oracle.</Typography>
          <Box component="pre" sx={{ m: 0, p: 2, maxHeight: 420, overflow: 'auto', bgcolor: '#f7f6f3', border: '1px solid #e8e5df', borderRadius: 1.5, fontSize: 12, whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
            {pendingOperation?.sql}
          </Box>
          {actionError && <Alert severity="error" sx={{ mt: 2 }}>{actionError}</Alert>}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button disabled={submitting} onClick={() => { setPendingOperation(null); setActionError(null); }} sx={buttonSx}>Cancel</Button>
          <Button variant="contained" disabled={submitting} onClick={() => void confirmOperation()} startIcon={submitting ? <CircularProgress size={14} color="inherit" /> : <Check size={15} />} sx={{ ...buttonSx, bgcolor: '#c94735', '&:hover': { bgcolor: '#a93d30' } }}>
            {submitting ? 'Starting…' : `Start ${pendingOperation?.kind ?? 'job'}`}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={directoryToDrop !== null} onClose={() => { if (!directoryBusy) setDirectoryToDrop(null); }} maxWidth="xs" fullWidth>
        <DialogTitle>Drop Oracle directory?</DialogTitle>
        <DialogContent>
          <Typography sx={{ fontSize: 14 }}>This removes the database directory object <strong>{directoryToDrop}</strong>. It does not delete files from the server filesystem.</Typography>
          {actionError && <Alert severity="error" sx={{ mt: 2 }}>{actionError}</Alert>}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button disabled={directoryBusy} onClick={() => setDirectoryToDrop(null)} sx={buttonSx}>Cancel</Button>
          <Button color="error" disabled={directoryBusy} onClick={() => void confirmDropDirectory()} startIcon={directoryBusy ? <CircularProgress size={14} /> : <Trash2 size={14} />} sx={buttonSx}>Drop directory</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={jobToStop !== null} onClose={() => { if (!submitting) setJobToStop(null); }} maxWidth="xs" fullWidth>
        <DialogTitle>Stop Data Pump job?</DialogTitle>
        <DialogContent>
          <Typography sx={{ fontSize: 14 }}>Send a stop request for <strong>{jobToStop}</strong>?</Typography>
          {actionError && <Alert severity="error" sx={{ mt: 2 }}>{actionError}</Alert>}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button disabled={submitting} onClick={() => setJobToStop(null)} sx={buttonSx}>Cancel</Button>
          <Button color="error" disabled={submitting} onClick={() => void confirmStopJob()} startIcon={submitting ? <CircularProgress size={14} /> : <Square size={13} />} sx={buttonSx}>Stop job</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={status !== null || statusError !== null || statusLoading} onClose={() => { setStatus(null); setStatusError(null); }} maxWidth="xs" fullWidth>
        <DialogTitle>Data Pump job status</DialogTitle>
        <DialogContent>
          {statusLoading && <CircularProgress size={20} />}
          {statusError && <Alert severity="error">{statusError}</Alert>}
          {status && (
            <Box sx={{ display: 'grid', gap: 1 }}>
              <Typography><strong>{status.jobName}</strong></Typography>
              <Typography>State: {status.state}</Typography>
              {status.progressPercent != null && <Typography>Progress: {status.progressPercent}%</Typography>}
              {status.bytesProcessed != null && <Typography>Bytes processed: {status.bytesProcessed.toLocaleString()}</Typography>}
              {status.errors.length > 0 && <Alert severity="error">{status.errors.join(', ')}</Alert>}
              {status.progressPercent == null && status.bytesProcessed == null && status.errors.length === 0 && (
                <Typography color="text.secondary" sx={{ fontSize: 12 }}>Progress details are not provided by the Data Pump service yet.</Typography>
              )}
            </Box>
          )}
        </DialogContent>
        <DialogActions><Button onClick={() => { setStatus(null); setStatusError(null); }} sx={buttonSx}>Close</Button></DialogActions>
      </Dialog>
      <Snackbar open={notice !== null} autoHideDuration={4500} onClose={() => setNotice(null)} message={notice} />
    </Box>
  );
}
