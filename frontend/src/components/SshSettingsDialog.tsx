import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, TextField, Typography } from "@mui/material";
import { useState } from "react";
import type { Server } from "@/graphql/servers";
import { configureServerSsh, removeServerSsh } from "@/graphql/servers";

type Props = { server: Server; open: boolean; onClose: () => void; onSaved: () => void };

export default function SshSettingsDialog({ server, open, onClose, onSaved }: Props) {
  const [host, setHost] = useState(server.host);
  const [port, setPort] = useState("22");
  const [username, setUsername] = useState("");
  const [fingerprint, setFingerprint] = useState("");
  const [privateKey, setPrivateKey] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function close() {
    setPrivateKey("");
    setError(null);
    onClose();
  }

  async function save() {
    if (!host.trim() || !username.trim() || !fingerprint.trim() || !privateKey.trim()) {
      setError("Complete every SSH field.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await configureServerSsh(server.id, {
        host: host.trim(), port: Number(port || 22), username: username.trim(),
        hostFingerprint: fingerprint.trim(), privateKey: privateKey.trim(),
      });
      close();
      onSaved();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not save SSH settings.");
    } finally {
      setBusy(false);
    }
  }

  async function remove() {
    setBusy(true);
    setError(null);
    try {
      await removeServerSsh(server.id);
      close();
      onSaved();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not remove SSH settings.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog open={open} onClose={close} fullWidth maxWidth="sm"
      onClick={(event) => event.stopPropagation()} onKeyDown={(event) => event.stopPropagation()}>
      <DialogTitle>SSH settings for {server.name}</DialogTitle>
      <DialogContent>
        <Box sx={{ display: "grid", gap: 2, pt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            Enter all fields to {server.sshConfigured ? "replace" : "add"} SSH access. The saved private key is never shown again.
            Verify the host fingerprint on the Oracle host before saving it here.
          </Typography>
          <TextField label="SSH host" value={host} onChange={(event) => setHost(event.target.value)} fullWidth />
          <TextField label="SSH port" type="number" value={port} onChange={(event) => setPort(event.target.value)} fullWidth />
          <TextField label="SSH username" value={username} onChange={(event) => setUsername(event.target.value)} fullWidth />
          <TextField label="SSH host fingerprint" placeholder="SHA256:..." value={fingerprint}
            onChange={(event) => setFingerprint(event.target.value)} fullWidth />
          <TextField label="SSH private key" value={privateKey} onChange={(event) => setPrivateKey(event.target.value)}
            multiline minRows={3} maxRows={7} fullWidth />
          {error && <Alert severity="error">{error}</Alert>}
        </Box>
      </DialogContent>
      <DialogActions>
        {server.sshConfigured && <Button color="error" disabled={busy} onClick={() => void remove()}>Remove SSH</Button>}
        <Button disabled={busy} onClick={close}>Cancel</Button>
        <Button variant="contained" disabled={busy} onClick={() => void save()}>Save SSH</Button>
      </DialogActions>
    </Dialog>
  );
}
