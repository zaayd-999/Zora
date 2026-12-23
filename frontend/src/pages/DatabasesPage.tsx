import { useOracleWorkspace } from '@/components/OracleWorkspaceContext';
/**
 * Databases & PDBs page — Oracle 19c multitenant CDB + PDB management.
 *
 * Sections (top → bottom):
 *  1. CDB overview strip   (CdbOverview)
 *  2. Toolbar              (PdbToolbar)
 *  3. PDB table            (PdbTable + PdbRowActions)
 *  4. PDB detail drawer    (PdbDrawer — lazy tabs)
 *  5. Create PDB modal     (CreatePdbModal → ConfirmSqlDialog)
 *  6. Action confirm       (ConfirmSqlDialog — for row actions)
 *  7. Operation log panel  (OperationLog — collapsible)
 *
 * State management: all local state + two hooks (usePdbs, useJob).
 * No third-party state library needed.
 */

import { Alert, Box, Typography } from '@mui/material';
import { Database } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';

import { CdbOverview } from '@/components/pdb/CdbOverview';
import { PdbToolbar, type PdbFilter } from '@/components/pdb/PdbToolbar';
import { PdbTable } from '@/components/pdb/PdbTable';
import { PdbDrawer } from '@/components/pdb/PdbDrawer';
import { CreatePdbModal } from '@/components/pdb/CreatePdbModal';
import { ConfirmSqlDialog } from '@/components/pdb/ConfirmSqlDialog';
import { OperationLog } from '@/components/pdb/OperationLog';

import { usePdbs } from '@/hooks/usePdbs';
import { useJob } from '@/hooks/useJob';
import { useRole } from '@/hooks/useRole';

import {
  openPdb,
  closePdb,
  savePdbState,
  createPdb,
  dropPdb,
  getSqlPreview,
  type Pdb,
  type CreatePdbInput,
} from '@/graphql/pdbs';
import type { PdbAction } from '@/components/pdb/PdbRowActions';

// ─── Types ────────────────────────────────────────────────────────────────────

type PendingAction = {
  pdb: Pdb;
  action: PdbAction;
};

// ─── Page ─────────────────────────────────────────────────────────────────────

export default function DatabasesPage() {
  const role = useRole();
  const {target:{serverId}} = useOracleWorkspace();

  const {
    pdbs,
    pdbsLoading,
    pdbsError,
    cdbInfo,
    cdbLoading,
    cdbError,
    refetch,
    autoRefresh,
    setAutoRefresh,
  } = usePdbs(serverId);

  // Track in-flight jobs per PDB name
  const [runningJobs, setRunningJobs] = useState<Record<string, boolean>>({});
  const [logRefreshKey, setLogRefreshKey] = useState(0);
  const runningPdbRef = useRef<string | null>(null);

  // When a job finishes, refetch everything and clear running state
  const { track: trackJob } = useJob({
    onDone: () => {
      if (runningPdbRef.current) {
        setRunningJobs((prev) => { const n = { ...prev }; delete n[runningPdbRef.current!]; return n; });
        runningPdbRef.current = null;
      }
      refetch();
      setLogRefreshKey((k) => k + 1);
    },
    onFailed: (job) => {
      if (runningPdbRef.current) {
        setRunningJobs((prev) => { const n = { ...prev }; delete n[runningPdbRef.current!]; return n; });
        runningPdbRef.current = null;
      }
      refetch();
      setLogRefreshKey((k) => k + 1);
      console.error('Job failed:', job);
    },
  });

  // ── Filters ──
  const [filter, setFilter] = useState<PdbFilter>({ search: '', openMode: '' });

  // ── Detail drawer ──
  const [drawerPdb, setDrawerPdb] = useState<Pdb | null>(null);

  // ── Row action → confirm dialog ──
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [actionSql, setActionSql] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  // sqlLoading is derived: we have a pending action but no sql/error yet
  const actionSqlLoading = pendingAction != null && actionSql == null && actionError == null;
  const [actionSubmitting, setActionSubmitting] = useState(false);

  // ── Create PDB modal ──
  const [createOpen, setCreateOpen] = useState(false);

  // Load SQL preview whenever a pending action is set
  useEffect(() => {
    if (!pendingAction) return;

    const { pdb, action } = pendingAction;
    let gqlAction = '';
    const input: Record<string, unknown> = { pdbName: pdb.name };

    switch (action.type) {
      case 'open':
        gqlAction = action.mode === 'READ_WRITE' ? 'OPEN_RW' : 'OPEN_RO';
        input.mode = action.mode;
        break;
      case 'close':
        gqlAction = 'CLOSE';
        input.immediate = action.immediate;
        break;
      case 'save_state':
        gqlAction = 'SAVE_STATE';
        break;
      case 'drop':
        gqlAction = 'DROP';
        break;
    }

    let cancelled = false;
    const load = async () => {
      // Reset is done via initial values when pendingAction changes
      try {
        const sql = await getSqlPreview(gqlAction, input as Parameters<typeof getSqlPreview>[1]);
        if (!cancelled) { setActionSql(sql); setActionError(null); }
      } catch (e: unknown) {
        if (!cancelled) {
          setActionError(e instanceof Error ? e.message : 'Could not load SQL preview.');
        }
      }
    };
    void load();
    return () => { cancelled = true; };
  }, [pendingAction]);

  // ── Execute confirmed action ──
  const executeAction = useCallback(async () => {
    if (!pendingAction) return;
    const { pdb, action } = pendingAction;

    setActionSubmitting(true);
    setActionError(null);

    try {
      let job;
      switch (action.type) {
        case 'open':
          job = await openPdb(pdb.name, action.mode, serverId);
          break;
        case 'close':
          job = await closePdb(pdb.name, action.immediate, serverId);
          break;
        case 'save_state':
          job = await savePdbState(pdb.name, serverId);
          break;
        case 'drop':
          job = await dropPdb(pdb.name, true, serverId);
          break;
        default:
          throw new Error('Unknown action');
      }

      // Mark PDB as having a running job
      setRunningJobs((prev) => ({ ...prev, [pdb.name]: true }));
      runningPdbRef.current = pdb.name;
      setPendingAction(null);
      setActionSql(null);

      // Start polling the job
      trackJob(job.id);

    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Operation failed.');
    } finally {
      setActionSubmitting(false);
    }
  }, [pendingAction, trackJob]);

  // ── Create PDB confirm ──
  const handleCreateConfirm = useCallback(async (input: CreatePdbInput) => {
    const job = await createPdb(input, serverId);
    trackJob(job.id);
    setLogRefreshKey((k) => k + 1);
  }, [trackJob]);

  // ── Confirmation dialog title / requireTyping ──
  const confirmTitle = pendingAction
    ? (() => {
        const { pdb, action } = pendingAction;
        switch (action.type) {
          case 'open': return `Open ${pdb.name} (${action.mode})`;
          case 'close': return `Close ${pdb.name}${action.immediate ? ' Immediate' : ''}`;
          case 'save_state': return `Save state for ${pdb.name}`;
          case 'drop': return `Drop PDB ${pdb.name}`;
        }
      })()
    : '';

  const requireTyping =
    pendingAction?.action.type === 'drop' ||
    (pendingAction?.action.type === 'close' && pendingAction.action.immediate)
      ? pendingAction.pdb.name
      : undefined;

  const activeSessions = pendingAction?.pdb.activeSessions;
  const sessionWarning =
    activeSessions != null && activeSessions > 0
      ? `${pendingAction?.pdb.name} has ${activeSessions} active session${activeSessions > 1 ? 's' : ''}. Proceeding may disconnect users.`
      : null;

  // ── Non-CDB banner ──
  const isNonCdb = cdbInfo != null && !cdbInfo.isCdb;

  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, px: { xs: 2, md: 3 }, py: 2.5, color: '#202124' }}>
      <Box sx={{ maxWidth: 1380, mx: 'auto', display: 'flex', flexDirection: 'column', gap: 2.5 }}>

        {/* Breadcrumb + title */}
        <Box>
          <Typography color="text.secondary" sx={{ fontSize: 13 }}>
            Oracle workspace / Databases &amp; PDBs
          </Typography>
          <Box
            sx={{
              display: 'flex',
              alignItems: { xs: 'flex-start', sm: 'center' },
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: 1,
              mt: 0.25,
            }}
          >
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
              <Box
                sx={{
                  width: 32,
                  height: 32,
                  display: 'grid',
                  placeItems: 'center',
                  color: '#c94735',
                  bgcolor: '#fff3ef',
                  border: '1px solid #f6ded7',
                  borderRadius: 1.5,
                }}
                aria-hidden="true"
              >
                <Database size={16} />
              </Box>
              <Typography component="h1" sx={{ fontSize: 22, fontWeight: 700 }}>
                Databases &amp; PDBs
              </Typography>
            </Box>
          </Box>
          <Typography color="text.secondary" sx={{ fontSize: 13, mt: 0.5 }}>
            Monitor and manage the container database and its pluggable databases.
          </Typography>
        </Box>

        {/* Non-CDB informational banner */}
        {isNonCdb && (
          <Alert severity="info" icon={<Database size={18} aria-hidden="true" />}>
            <strong>{cdbInfo?.name}</strong> is a non-CDB instance. Pluggable database management is not available.
          </Alert>
        )}

        {/* 1 — CDB overview strip */}
        <section aria-labelledby="cdb-overview-heading">
          <Typography
            id="cdb-overview-heading"
            sx={{ fontSize: 12, fontWeight: 600, color: '#8a8a8a', letterSpacing: 0.8, mb: 1 }}
          >
            CONTAINER DATABASE
          </Typography>
          <CdbOverview
            cdbInfo={cdbInfo}
            cdbLoading={cdbLoading}
            cdbError={cdbError}
            pdbs={pdbs}
            onRetry={refetch}
          />
        </section>

        {/* 2 + 3 — Toolbar + PDB table (hidden for non-CDB) */}
        {!isNonCdb && (
          <section aria-labelledby="pdb-table-heading">
            <Typography
              id="pdb-table-heading"
              sx={{ fontSize: 12, fontWeight: 600, color: '#8a8a8a', letterSpacing: 0.8, mb: 1.5 }}
            >
              PLUGGABLE DATABASES
            </Typography>

            <PdbToolbar
              filter={filter}
              onFilterChange={setFilter}
              onRefresh={refetch}
              refreshing={pdbsLoading}
              autoRefresh={autoRefresh}
              onAutoRefreshChange={setAutoRefresh}
              onCreatePdb={() => setCreateOpen(true)}
              role={role}
            />

            {pdbsError && (
              <Alert severity="error" sx={{ mt: 1.5 }}>
                <strong>Could not load PDBs:</strong> {pdbsError}
              </Alert>
            )}

            <Box sx={{ mt: 1.5 }}>
              <PdbTable
                pdbs={pdbs}
                loading={pdbsLoading}
                error={null /* shown separately above */}
                filter={filter}
                role={role}
                runningJobs={runningJobs}
                onAction={(pdb, action) => {
                  setPendingAction({ pdb, action });
                  setActionSql(null);
                  setActionError(null);
                }}
                onRowClick={(pdb) => setDrawerPdb(pdb)}
              />
            </Box>
          </section>
        )}

        {/* 6 — Operation log */}
        <OperationLog refreshKey={logRefreshKey} />
      </Box>

      {/* 4 — PDB detail drawer */}
      <PdbDrawer
        pdb={drawerPdb}
        onClose={() => setDrawerPdb(null)}
      />

      {/* 5 — Create PDB modal */}
      <CreatePdbModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onConfirm={handleCreateConfirm}
      />

      {/* Row-action confirm dialog */}
      <ConfirmSqlDialog
        open={pendingAction != null}
        title={confirmTitle}
        sql={actionSql}
        sqlLoading={actionSqlLoading}
        confirmLabel={pendingAction?.action.type === 'drop' ? 'Drop PDB' : 'Confirm'}
        requireTyping={requireTyping}
        warning={sessionWarning}
        submitting={actionSubmitting}
        error={actionError}
        onConfirm={executeAction}
        onCancel={() => {
          setPendingAction(null);
          setActionSql(null);
          setActionError(null);
        }}
      />
    </Box>
  );
}
