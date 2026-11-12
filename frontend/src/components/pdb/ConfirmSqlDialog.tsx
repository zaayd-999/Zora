import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import { Check, Copy, X } from 'lucide-react';
import { useState } from 'react';

type Props = {
  open: boolean;
  title: string;
  sql: string | null; // null = loading
  sqlLoading: boolean;
  confirmLabel?: string;
  /** When set, user must type this string exactly to enable confirm */
  requireTyping?: string;
  /** Warning shown above SQL (e.g. active sessions) */
  warning?: string | null;
  submitting: boolean;
  error: string | null;
  onConfirm: () => void;
  onCancel: () => void;
};

export function ConfirmSqlDialog({
  open,
  title,
  sql,
  sqlLoading,
  confirmLabel = 'Confirm',
  requireTyping,
  warning,
  submitting,
  error,
  onConfirm,
  onCancel,
}: Props) {
  const [typed, setTyped] = useState('');
  const [copied, setCopied] = useState(false);

  const canConfirm =
    !submitting &&
    sql != null &&
    (requireTyping == null || typed === requireTyping);

  function handleCopy() {
    if (!sql) return;
    navigator.clipboard.writeText(sql).then(() => {
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    });
  }

  function handleClose() {
    if (!submitting) {
      setTyped('');
      onCancel();
    }
  }

  return (
    <Dialog
      open={open}
      onClose={handleClose}
      fullWidth
      maxWidth="sm"
      aria-labelledby="confirm-sql-dialog-title"
    >
      <DialogTitle
        id="confirm-sql-dialog-title"
        sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', pb: 1 }}
      >
        <Typography sx={{ fontSize: 16, fontWeight: 600 }}>{title}</Typography>
        <IconButton
          size="small"
          onClick={handleClose}
          disabled={submitting}
          aria-label="Close dialog"
        >
          <X size={16} aria-hidden="true" />
        </IconButton>
      </DialogTitle>

      <DialogContent sx={{ pt: 1 }}>
        {warning && (
          <Alert severity="warning" sx={{ mb: 2, fontSize: 12 }}>
            {warning}
          </Alert>
        )}

        {/* SQL preview */}
        <Typography sx={{ fontSize: 12, fontWeight: 600, color: '#687080', mb: 0.75 }}>
          SQL that will be executed
        </Typography>
        <Box
          sx={{
            position: 'relative',
            bgcolor: '#f7f6f3',
            border: '1px solid #e8e5df',
            borderRadius: 1.5,
            p: 1.5,
            minHeight: 72,
          }}
        >
          {sqlLoading ? (
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, color: '#8a8a8a' }}>
              <CircularProgress size={14} sx={{ color: '#8a8a8a' }} />
              <Typography sx={{ fontSize: 12 }}>Loading SQL preview…</Typography>
            </Box>
          ) : (
            <Typography
              component="pre"
              sx={{ m: 0, fontSize: 12, fontFamily: 'monospace', whiteSpace: 'pre-wrap', wordBreak: 'break-all', pr: 4 }}
            >
              {sql ?? '—'}
            </Typography>
          )}
          {sql && (
            <Tooltip title={copied ? 'Copied!' : 'Copy SQL'}>
              <IconButton
                size="small"
                onClick={handleCopy}
                aria-label="Copy SQL to clipboard"
                sx={{ position: 'absolute', top: 6, right: 6 }}
              >
                {copied ? <Check size={14} color="#28734f" aria-hidden="true" /> : <Copy size={14} aria-hidden="true" />}
              </IconButton>
            </Tooltip>
          )}
        </Box>

        {/* Confirm by typing */}
        {requireTyping && (
          <Box sx={{ mt: 2.5 }}>
            <Typography sx={{ fontSize: 12, mb: 1 }}>
              Type <strong>{requireTyping}</strong> to confirm:
            </Typography>
            <TextField
              size="small"
              fullWidth
              value={typed}
              onChange={(e) => setTyped(e.target.value)}
              placeholder={requireTyping}
              slotProps={{ htmlInput: { 'aria-label': `Type ${requireTyping} to confirm` } }}
              error={typed.length > 0 && typed !== requireTyping}
              sx={{ fontFamily: 'monospace' }}
            />
          </Box>
        )}

        {error && (
          <Alert severity="error" sx={{ mt: 2, fontSize: 12 }}>
            {error}
          </Alert>
        )}
      </DialogContent>

      <DialogActions sx={{ px: 3, pb: 2.5 }}>
        <Button
          onClick={handleClose}
          disabled={submitting}
          sx={{ textTransform: 'none', color: '#62656c' }}
        >
          Cancel
        </Button>
        <Button
          variant="contained"
          onClick={() => { if (canConfirm) onConfirm(); }}
          disabled={!canConfirm}
          startIcon={submitting ? <CircularProgress size={14} color="inherit" /> : undefined}
          sx={{
            bgcolor: '#c94735',
            textTransform: 'none',
            '&:hover': { bgcolor: '#a93d30' },
          }}
        >
          {submitting ? 'Working…' : confirmLabel}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
