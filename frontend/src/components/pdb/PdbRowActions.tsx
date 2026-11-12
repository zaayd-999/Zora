import {
  Box,
  Divider,
  IconButton,
  ListItemIcon,
  ListItemText,
  Menu,
  MenuItem,
  Tooltip,
} from '@mui/material';
import {
  BookmarkCheck,
  ChevronDown,
  CircleDot,
  CircleMinus,
  Loader,
  Trash2,
  Unlock,
} from 'lucide-react';
import { useState } from 'react';
import type { OpenMode, Pdb } from '@/graphql/pdbs';
import type { UserRole } from '@/hooks/useRole';

export type PdbAction =
  | { type: 'open'; mode: OpenMode }
  | { type: 'close'; immediate: boolean }
  | { type: 'save_state' }
  | { type: 'drop' };

type Props = {
  pdb: Pdb;
  role: UserRole;
  isRunning: boolean;
  onAction: (action: PdbAction) => void;
};

const SYSTEM_PDBS = new Set(['CDB$ROOT', 'PDB$SEED']);

export function PdbRowActions({ pdb, role, isRunning, onAction }: Props) {
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);

  const isSystem = SYSTEM_PDBS.has(pdb.name);
  const disabled = isSystem || role === 'viewer' || isRunning;

  const canOpen = !isSystem && pdb.openMode === 'MOUNTED';
  const canClose =
    !isSystem &&
    (pdb.openMode === 'READ_WRITE' || pdb.openMode === 'READ_ONLY');
  const canSaveState = !isSystem;
  const canDrop = !isSystem;

  if (isSystem) {
    return (
      <Box sx={{ fontSize: 11, color: '#a0a0a0', px: 1 }}>
        System
      </Box>
    );
  }

  if (isRunning) {
    return (
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, color: '#c94735' }}>
        <Loader size={14} className="spin" aria-hidden="true" />
        <Box component="span" sx={{ fontSize: 11 }}>
          Running…
        </Box>
      </Box>
    );
  }

  return (
    <>
      <Tooltip title={role === 'viewer' ? 'Read-only access' : 'PDB actions'}>
        <span>
          <IconButton
            size="small"
            disabled={disabled}
            onClick={(e) => setAnchor(e.currentTarget)}
            aria-label={`Actions for ${pdb.name}`}
            aria-haspopup="menu"
            aria-expanded={Boolean(anchor)}
            sx={{ fontSize: 12 }}
          >
            <ChevronDown size={16} aria-hidden="true" />
          </IconButton>
        </span>
      </Tooltip>

      <Menu
        anchorEl={anchor}
        open={Boolean(anchor)}
        onClose={() => setAnchor(null)}
        slotProps={{
          list: { 'aria-label': `Actions for ${pdb.name}` },
          paper: { sx: { minWidth: 200, borderRadius: 2, mt: 0.5 } },
        }}
      >
        {/* Open submenu items */}
        <MenuItem
          disabled={!canOpen}
          onClick={() => { setAnchor(null); onAction({ type: 'open', mode: 'READ_WRITE' }); }}
        >
          <ListItemIcon><Unlock size={15} aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Open Read / Write"
            slotProps={{ primary: { sx: { fontSize: 13 } }, secondary: { sx: { fontSize: 11 } } }}
            secondary={!canOpen ? 'Already open' : undefined}
          />
        </MenuItem>

        <MenuItem
          disabled={!canOpen}
          onClick={() => { setAnchor(null); onAction({ type: 'open', mode: 'READ_ONLY' }); }}
        >
          <ListItemIcon><CircleDot size={15} aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Open Read Only"
            slotProps={{ primary: { sx: { fontSize: 13 } } }}
          />
        </MenuItem>

        <Divider />

        <MenuItem
          disabled={!canClose}
          onClick={() => { setAnchor(null); onAction({ type: 'close', immediate: false }); }}
        >
          <ListItemIcon><CircleMinus size={15} aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Close"
            slotProps={{ primary: { sx: { fontSize: 13 } }, secondary: { sx: { fontSize: 11 } } }}
            secondary={!canClose ? 'Already mounted/closed' : undefined}
          />
        </MenuItem>

        <MenuItem
          disabled={!canClose}
          onClick={() => { setAnchor(null); onAction({ type: 'close', immediate: true }); }}
        >
          <ListItemIcon><CircleMinus size={15} color="#c94735" aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Close Immediate"
            slotProps={{ primary: { sx: { fontSize: 13, color: '#c94735' } } }}
          />
        </MenuItem>

        <Divider />

        <MenuItem
          disabled={!canSaveState}
          onClick={() => { setAnchor(null); onAction({ type: 'save_state' }); }}
        >
          <ListItemIcon><BookmarkCheck size={15} aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Save State"
            slotProps={{ primary: { sx: { fontSize: 13 } } }}
          />
        </MenuItem>

        <Divider />

        <MenuItem
          disabled={!canDrop}
          onClick={() => { setAnchor(null); onAction({ type: 'drop' }); }}
          sx={{ color: '#c94735' }}
        >
          <ListItemIcon><Trash2 size={15} color="#c94735" aria-hidden="true" /></ListItemIcon>
          <ListItemText
            primary="Drop PDB…"
            slotProps={{ primary: { sx: { fontSize: 13, color: '#c94735' } } }}
          />
        </MenuItem>
      </Menu>
    </>
  );
}
