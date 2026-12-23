import {
  Box,
  Button,
  FormControlLabel,
  InputAdornment,
  MenuItem,
  Switch,
  TextField,
  Tooltip,
} from '@mui/material';
import { Plus, RefreshCw, Search } from 'lucide-react';
import type { OpenMode } from '@/graphql/pdbs';
import type { UserRole } from '@/hooks/useRole';

export type PdbFilter = {
  search: string;
  openMode: OpenMode | '';
};

type Props = {
  filter: PdbFilter;
  onFilterChange: (f: PdbFilter) => void;
  onRefresh: () => void;
  refreshing: boolean;
  autoRefresh: boolean;
  onAutoRefreshChange: (on: boolean) => void;
  onCreatePdb: () => void;
  role: UserRole;
};

const openModes: { value: OpenMode | ''; label: string }[] = [
  { value: '', label: 'All modes' },
  { value: 'READ_WRITE', label: 'Read / Write' },
  { value: 'READ_ONLY', label: 'Read Only' },
  { value: 'MOUNTED', label: 'Mounted' },
  { value: 'MIGRATE', label: 'Migrate' },
];

export function PdbToolbar({
  filter,
  onFilterChange,
  onRefresh,
  refreshing,
  autoRefresh,
  onAutoRefreshChange,
  onCreatePdb,
  role,
}: Props) {
  return (
    <Box
      sx={{
        display: 'flex',
        flexWrap: 'wrap',
        alignItems: 'center',
        gap: 1.25,
      }}
      aria-label="PDB table toolbar"
    >
      {/* Search */}
      <TextField
        size="small"
        placeholder="Search by name…"
        value={filter.search}
        onChange={(e) => onFilterChange({ ...filter, search: e.target.value })}
        slotProps={{
          htmlInput: { 'aria-label': 'Search PDB by name' },
          input: {
            startAdornment: (
              <InputAdornment position="start">
                <Search size={15} color="#8a8a8a" aria-hidden="true" />
              </InputAdornment>
            ),
          },
        }}
        sx={{ minWidth: 200, bgcolor: 'white' }}
      />

      {/* Open mode filter */}
      <TextField
        select
        size="small"
        value={filter.openMode}
        onChange={(e) => onFilterChange({ ...filter, openMode: e.target.value as OpenMode | '' })}
        slotProps={{ htmlInput: { 'aria-label': 'Filter by open mode' } }}
        sx={{ minWidth: 160, bgcolor: 'white' }}
      >
        {openModes.map(({ value, label }) => (
          <MenuItem key={value} value={value}>
            {label}
          </MenuItem>
        ))}
      </TextField>

      {/* Spacer */}
      <Box sx={{ flex: 1 }} />

      {/* Auto-refresh toggle */}
      <FormControlLabel
        control={
          <Switch
            checked={autoRefresh}
            onChange={(e) => onAutoRefreshChange(e.target.checked)}
            size="small"
            sx={{
              '& .MuiSwitch-switchBase.Mui-checked': { color: '#c94735' },
              '& .MuiSwitch-switchBase.Mui-checked + .MuiSwitch-track': { bgcolor: '#c94735' },
            }}
          />
        }
        label={
          <Box component="span" sx={{ fontSize: 12, color: '#687080' }}>
            Auto-refresh (10s)
          </Box>
        }
        sx={{ mr: 0, ml: 0 }}
      />

      {/* Refresh button */}
      <Tooltip title="Refresh PDB list">
        <span>
          <Button
            variant="outlined"
            size="small"
            disabled={refreshing}
            onClick={onRefresh}
            startIcon={<RefreshCw size={14} aria-hidden="true" />}
            aria-label="Refresh PDB list"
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

      {/* Create PDB */}
      <Tooltip title={role === 'viewer' ? 'You have read-only access' : 'Create a new pluggable database'}>
        <span>
          <Button
            variant="contained"
            size="small"
            disabled={role === 'viewer'}
            onClick={onCreatePdb}
            startIcon={<Plus size={15} aria-hidden="true" />}
            sx={{
              bgcolor: '#c94735',
              color: 'white',
              fontSize: 12,
              textTransform: 'none',
              '&:hover': { bgcolor: '#a93d30' },
            }}
          >
            Create PDB
          </Button>
        </span>
      </Tooltip>
    </Box>
  );
}
