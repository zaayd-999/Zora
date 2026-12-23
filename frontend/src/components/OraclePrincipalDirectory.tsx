import { Alert, Box, Button, Chip, CircularProgress, Dialog, DialogActions, DialogContent,
  DialogTitle, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer,
  TableHead, TableRow, TextField, Typography } from "@mui/material";
import { RefreshCw, Users } from "lucide-react";
import { useEffect, useState } from "react";
import { editOraclePrincipal, listOraclePrincipals, type OraclePrincipal, type OraclePrincipalAction } from "@/graphql/administration";
import { getAuthSession } from "@/graphql/authSession";

const privileges = ["CREATE TABLE", "CREATE VIEW", "CREATE SEQUENCE", "CREATE PROCEDURE", "CREATE TRIGGER"];
const actions: Record<OraclePrincipalAction, string> = {
  LOCK: "Lock account", UNLOCK: "Unlock account", RESET_PASSWORD: "Reset password",
  GRANT_PRIVILEGE: "Grant privilege", REVOKE_PRIVILEGE: "Revoke privilege",
};

export default function OraclePrincipalDirectory({ serverId, revision }: { serverId: string; revision: number }) {
  const [items, setItems] = useState<OraclePrincipal[]>([]);
  const [kind, setKind] = useState<"USER" | "ROLE">("USER");
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(Boolean(serverId));
  const [error, setError] = useState("");
  const [refresh, setRefresh] = useState(0);
  const [selected, setSelected] = useState<OraclePrincipal | null>(null);
  const [notice, setNotice] = useState("");
  const isAdmin = getAuthSession()?.user.role === "admin";

  useEffect(() => {
    if (!serverId) return;
    let active = true;
    listOraclePrincipals(serverId).then((result) => {
      if (active) { setItems(result); setError(""); }
    }).catch((cause: unknown) => {
      if (active) { setItems([]); setError(cause instanceof Error ? cause.message : "Could not load Oracle users and roles."); }
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [serverId, revision, refresh]);

  const needle = search.trim().toLowerCase();
  const filtered = items.filter((item) => item.kind === kind &&
    [item.name, item.accountStatus ?? "", ...item.roles, ...item.privileges].some((v) => v.toLowerCase().includes(needle)));

  function reload() { setLoading(true); setError(""); setRefresh((n) => n + 1); }

  return <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, mt: 2.5, borderColor: "#e8e5df", borderRadius: 2 }}>
    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1, mb: 2 }}>
      <Stack direction="row" sx={{ alignItems: "center", gap: 1 }}>
        <Users size={18} color="#62656c" />
        <Typography component="h2" sx={{ fontWeight: 700 }}>Existing users &amp; roles</Typography>
      </Stack>
      <Button startIcon={<RefreshCw size={16} />} onClick={reload} disabled={!serverId || loading}>Refresh</Button>
    </Stack>
    {!serverId ? <Alert severity="info">Select an Oracle server to view its accounts and roles.</Alert> : <>
      <Stack direction={{ xs: "column", sm: "row" }} sx={{ gap: 1.5, mb: 2 }}>
        <Stack direction="row" sx={{ gap: 1 }}>
          <Button variant={kind === "USER" ? "contained" : "outlined"} onClick={() => setKind("USER")}>Users ({items.filter(i => i.kind === "USER").length})</Button>
          <Button variant={kind === "ROLE" ? "contained" : "outlined"} onClick={() => setKind("ROLE")}>Roles ({items.filter(i => i.kind === "ROLE").length})</Button>
        </Stack>
        <TextField size="small" label="Search name, status or grant" value={search} onChange={(e) => setSearch(e.target.value)} sx={{ flex: 1 }} />
      </Stack>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      {notice && <Alert severity="success" onClose={() => setNotice("")} sx={{ mb: 2 }}>{notice}</Alert>}
      {!isAdmin && <Alert severity="info" sx={{ mb: 2 }}>Only Zora administrators can edit accounts or roles.</Alert>}
      {loading ? <Box sx={{ textAlign: "center", p: 4 }}><CircularProgress size={28} /></Box> : !error && <TableContainer sx={{ maxHeight: 560 }}>
        <Table size="small" stickyHeader aria-label="Oracle users and roles">
          <TableHead><TableRow><TableCell>Name</TableCell>{kind === "USER" && <TableCell>Account status</TableCell>}
            <TableCell>Direct roles</TableCell><TableCell>System grants</TableCell><TableCell align="right">Actions</TableCell></TableRow></TableHead>
          <TableBody>{filtered.map((item) => <TableRow key={`${item.kind}:${item.name}`} hover>
            <TableCell sx={{ fontWeight: 600, overflowWrap: "anywhere" }}>{item.name}</TableCell>
            {kind === "USER" && <TableCell><Chip size="small" label={item.accountStatus ?? "Unknown"} color={item.accountStatus === "OPEN" ? "success" : "default"} variant="outlined" /></TableCell>}
            <TableCell>{item.roles.length}</TableCell><TableCell>{item.privileges.length}</TableCell>
            <TableCell align="right"><Button size="small" onClick={() => setSelected(item)}>{item.editable && isAdmin ? "Edit" : "View"}</Button></TableCell>
          </TableRow>)}
          {!filtered.length && <TableRow><TableCell colSpan={kind === "USER" ? 5 : 4} align="center" sx={{ py: 4 }}>No matching {kind.toLowerCase()}s.</TableCell></TableRow>}</TableBody>
        </Table>
      </TableContainer>}
    </>}
    {selected && <PrincipalDialog key={`${selected.kind}:${selected.name}`} principal={selected} serverId={serverId}
      canEdit={isAdmin && selected.editable} onClose={() => setSelected(null)} onSaved={() => {
        setSelected(null); setNotice("Oracle change applied. Refreshing the directory."); reload();
      }} />}
  </Paper>;
}

function PrincipalDialog({ principal, serverId, canEdit, onClose, onSaved }: {
  principal: OraclePrincipal; serverId: string; canEdit: boolean; onClose: () => void; onSaved: () => void;
}) {
  const availableGrants = privileges.filter(p => !principal.privileges.includes(p));
  const options = (Object.keys(actions) as OraclePrincipalAction[]).filter(a => {
    if (a === "GRANT_PRIVILEGE") return availableGrants.length > 0;
    if (a === "REVOKE_PRIVILEGE") return principal.revocablePrivileges.length > 0;
    return principal.kind === "USER";
  });
  const [action, setAction] = useState<OraclePrincipalAction | "">(options[0] ?? "");
  const [value, setValue] = useState("");
  const [adminPassword, setAdminPassword] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");
  const needsPrivilege = action === "GRANT_PRIVILEGE" || action === "REVOKE_PRIVILEGE";
  const valid = Boolean(canEdit && action && adminPassword && !pending &&
    (!needsPrivilege || value) && (action !== "RESET_PASSWORD" || (value.length >= 12 && value.length <= 128 && !/["\u0000-\u001f\u007f]/.test(value))));
  async function save() {
    if (!valid || !action) return;
    setPending(true); setError("");
    try {
      if (!await editOraclePrincipal(serverId, principal, action, needsPrivilege || action === "RESET_PASSWORD" ? value : null, adminPassword)) {
        throw new Error("Oracle did not confirm the change.");
      }
      onSaved();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Oracle change failed."); }
    finally { setPending(false); setAdminPassword(""); if (action === "RESET_PASSWORD") setValue(""); }
  }
  return <Dialog open onClose={pending ? undefined : onClose} fullWidth maxWidth="sm">
    <DialogTitle>{principal.name} — {principal.kind === "USER" ? "User" : "Role"}</DialogTitle>
    <DialogContent dividers>
      <Typography variant="body2" sx={{ fontWeight: 600, mb: 1 }}>Direct role memberships</Typography>
      <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.5, mb: 2 }}>{principal.roles.length ? principal.roles.map(r => <Chip key={r} size="small" label={r} />) : <Typography variant="body2" color="text.secondary">None</Typography>}</Stack>
      <Typography variant="body2" sx={{ fontWeight: 600, mb: 1 }}>Direct system privileges</Typography>
      <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.5, mb: 2 }}>{principal.privileges.length ? principal.privileges.map(p => <Chip key={p} size="small" variant="outlined" label={p} />) : <Typography variant="body2" color="text.secondary">None</Typography>}</Stack>
      {!canEdit ? <Alert severity="info">Read-only: system, common, inherited, active administrator accounts and non-admin sessions cannot be edited.</Alert> :
        <Stack sx={{ gap: 2 }}>
          <TextField select label="Action" value={action} onChange={e => { setAction(e.target.value as OraclePrincipalAction); setValue(""); }} disabled={pending || !options.length}>
            {!options.length && <MenuItem value="">No permitted changes available</MenuItem>}
            {options.map(a => <MenuItem key={a} value={a}>{actions[a]}</MenuItem>)}
          </TextField>
          {needsPrivilege && <TextField select label="Privilege" value={value} onChange={e => setValue(e.target.value)} disabled={pending}>
            {(action === "GRANT_PRIVILEGE" ? availableGrants : principal.revocablePrivileges).map(p => <MenuItem key={p} value={p}>{p}</MenuItem>)}
          </TextField>}
          {action === "RESET_PASSWORD" && <TextField label="New password" type="password" autoComplete="new-password" value={value} onChange={e => setValue(e.target.value)} helperText="At least 12 characters, without quotes or control characters." disabled={pending} />}
          <TextField label="Re-enter Oracle administrator password" type="password" autoComplete="current-password" value={adminPassword} onChange={e => setAdminPassword(e.target.value)} disabled={pending || !action} />
          <Alert severity="warning">This change takes effect directly in Oracle. Role memberships are view-only; only permitted local system grants can be edited.</Alert>
        </Stack>}
      {error && <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>}
    </DialogContent>
    <DialogActions><Button onClick={onClose} disabled={pending}>Close</Button>{canEdit && <Button variant="contained" disabled={!valid} onClick={() => void save()}>{pending ? "Applying…" : "Apply change"}</Button>}</DialogActions>
  </Dialog>;
}
