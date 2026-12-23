import {
  Alert,
  Box,
  Button,
  Checkbox,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  IconButton,
  InputAdornment,
  TextField,
  Typography,
} from '@mui/material';
import { X } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { getSqlPreview, type CreatePdbInput } from '@/graphql/pdbs';
import { ConfirmSqlDialog } from './ConfirmSqlDialog';

const PDB_NAME_RE = /^[A-Za-z][A-Za-z0-9_]{0,29}$/;

type Props = {
  open: boolean;
  onClose: () => void;
  /** Called with the CreatePdbInput once the user confirms. The caller runs the mutation. */
  onConfirm: (input: CreatePdbInput) => Promise<void>;
};

type FormState = {
  name: string;
  adminUser: string;
  adminPassword: string;
  confirmPassword: string;
  maxSizeGb: string;
  openAfterCreate: boolean;
};

const INITIAL: FormState = {
  name: '',
  adminUser: '',
  adminPassword: '',
  confirmPassword: '',
  maxSizeGb: '',
  openAfterCreate: true,
};

export function CreatePdbModal({ open, onClose, onConfirm }: Props) {
  const [form, setForm] = useState<FormState>(INITIAL);
  const [showConfirm, setShowConfirm] = useState(false);
  const [sql, setSql] = useState<string | null>(null);
  const [sqlLoading, setSqlLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const nameValid = PDB_NAME_RE.test(form.name);
  const adminUserValid = form.adminUser.trim().length > 0;
  const passwordValid = form.adminPassword.length >= 4;
  const passwordsMatch = form.adminPassword === form.confirmPassword;
  const maxSizeValid = form.maxSizeGb === '' || (Number(form.maxSizeGb) > 0 && !isNaN(Number(form.maxSizeGb)));
  const formValid = nameValid && adminUserValid && passwordValid && passwordsMatch && maxSizeValid;

  function set(key: keyof FormState, value: string | boolean) {
    setForm((prev) => ({ ...prev, [key]: value }));
  }

  async function handlePreview(e: FormEvent) {
    e.preventDefault();
    if (!formValid) return;
    setSqlLoading(true);
    setSql(null);
    setError(null);
    try {
      const preview = await getSqlPreview('CREATE', {
        pdbName: form.name.toUpperCase(),
        adminUser: form.adminUser,
        openAfterCreate: form.openAfterCreate,
        maxSizeBytes: form.maxSizeGb ? Math.round(Number(form.maxSizeGb) * 1024 ** 3) : undefined,
      });
      setSql(preview);
      setShowConfirm(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not load SQL preview.');
    } finally {
      setSqlLoading(false);
    }
  }

  async function handleConfirm() {
    setSubmitting(true);
    setError(null);
    try {
      await onConfirm({
        name: form.name.toUpperCase(),
        adminUser: form.adminUser,
        adminPassword: form.adminPassword,
        maxSizeBytes: form.maxSizeGb ? Math.round(Number(form.maxSizeGb) * 1024 ** 3) : undefined,
        openAfterCreate: form.openAfterCreate,
      });
      setShowConfirm(false);
      handleClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Create PDB failed.');
    } finally {
      setSubmitting(false);
    }
  }

  function handleClose() {
    if (!submitting) {
      setForm(INITIAL);
      setSql(null);
      setError(null);
      setShowConfirm(false);
      onClose();
    }
  }

  return (
    <>
      <Dialog
        open={open && !showConfirm}
        onClose={handleClose}
        fullWidth
        maxWidth="sm"
        aria-labelledby="create-pdb-dialog-title"
      >
        <DialogTitle
          id="create-pdb-dialog-title"
          sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', pb: 1 }}
        >
          <Typography sx={{ fontSize: 16, fontWeight: 600 }}>Create pluggable database</Typography>
          <IconButton size="small" onClick={handleClose} disabled={submitting} aria-label="Close dialog">
            <X size={16} aria-hidden="true" />
          </IconButton>
        </DialogTitle>

        <Box component="form" onSubmit={handlePreview}>
          <DialogContent sx={{ pt: 1, display: 'grid', gap: 2 }}>
            <Alert severity="info" sx={{ fontSize: 12 }}>
              A SQL preview will be shown before the PDB is created.
            </Alert>

            <TextField
              label="PDB name"
              value={form.name}
              onChange={(e) => set('name', e.target.value)}
              error={form.name.length > 0 && !nameValid}
              helperText="Start with a letter; letters, numbers, underscores — up to 30 characters."
              autoComplete="off"
              slotProps={{ htmlInput: { 'aria-label': 'PDB name', style: { fontFamily: 'monospace', textTransform: 'uppercase' } } }}
            />

            <TextField
              label="Admin user"
              value={form.adminUser}
              onChange={(e) => set('adminUser', e.target.value)}
              error={form.adminUser.length > 0 && !adminUserValid}
              helperText="Local admin account created inside the PDB."
              autoComplete="off"
            />

            <TextField
              label="Admin password"
              type="password"
              value={form.adminPassword}
              onChange={(e) => set('adminPassword', e.target.value)}
              error={form.adminPassword.length > 0 && !passwordValid}
              helperText="Minimum 4 characters."
              autoComplete="new-password"
            />

            <TextField
              label="Confirm password"
              type="password"
              value={form.confirmPassword}
              onChange={(e) => set('confirmPassword', e.target.value)}
              error={form.confirmPassword.length > 0 && !passwordsMatch}
              helperText={form.confirmPassword.length > 0 && !passwordsMatch ? 'Passwords do not match.' : ''}
              autoComplete="new-password"
            />

            <TextField
              label="Max storage size (optional)"
              value={form.maxSizeGb}
              onChange={(e) => set('maxSizeGb', e.target.value)}
              error={form.maxSizeGb.length > 0 && !maxSizeValid}
              helperText="Leave blank for unlimited. Value in GB."
              slotProps={{
                input: { endAdornment: <InputAdornment position="end">GB</InputAdornment> },
                htmlInput: { inputMode: 'decimal', 'aria-label': 'Max storage in GB' },
              }}
            />

            <FormControlLabel
              control={
                <Checkbox
                  checked={form.openAfterCreate}
                  onChange={(e) => set('openAfterCreate', e.target.checked)}
                  sx={{ '&.Mui-checked': { color: '#c94735' } }}
                />
              }
              label={<Typography sx={{ fontSize: 13 }}>Open after creation (READ WRITE)</Typography>}
            />

            {error && <Alert severity="error" sx={{ fontSize: 12 }}>{error}</Alert>}
          </DialogContent>

          <DialogActions sx={{ px: 3, pb: 2.5 }}>
            <Button onClick={handleClose} disabled={submitting} sx={{ textTransform: 'none', color: '#62656c' }}>
              Cancel
            </Button>
            <Button
              type="submit"
              variant="contained"
              disabled={!formValid || sqlLoading}
              startIcon={sqlLoading ? <CircularProgress size={14} color="inherit" /> : undefined}
              sx={{ bgcolor: '#c94735', textTransform: 'none', '&:hover': { bgcolor: '#a93d30' } }}
            >
              {sqlLoading ? 'Loading preview…' : 'Review SQL & Create'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      <ConfirmSqlDialog
        open={showConfirm}
        title={`Create PDB: ${form.name.toUpperCase()}`}
        sql={sql}
        sqlLoading={sqlLoading}
        confirmLabel="Create PDB"
        warning={null}
        submitting={submitting}
        error={error}
        onConfirm={handleConfirm}
        onCancel={() => { setShowConfirm(false); setError(null); }}
      />
    </>
  );
}
