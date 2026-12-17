import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  Switch,
  TextField,
  Typography,
} from "@mui/material";
import { useState } from "react";
import type { ServerInput } from "@/graphql/servers";
import { addServer } from "@/graphql/servers";

type AddServerDialogProps = {
  open: boolean;
  onClose: () => void;
  onAdded: (state: "CONNECTED" | "NOT_CONNECTED") => void;
};

export default function AddServerDialog({
  open,
  onClose,
  onAdded,
}: AddServerDialogProps) {
  const [values, setValues] = useState({
    name: "",
    host: "",
    port: "1521",
    serviceName: "",
    username: "",
    password: "",
    sshHost: "",
    sshPort: "22",
    sshUsername: "",
    sshFingerprint: "",
    sshPrivateKey: "",
  });
  const [sshEnabled, setSshEnabled] = useState(false);
  const [ submitting, setSubmitting ] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function setValue(field: keyof typeof values, value: string) {
    setValues((current) => ({ ...current, [field]: value }));
  }

  function handleClose() {
    setValue("sshPrivateKey", "");
    setValue("password", "");
    setError(null);
    onClose();
  }

  async function handleConnect() {
    if (!values.name.trim() || !values.host.trim()) {
      setError("Server name and host are required.");
      return;
    }
    if (sshEnabled && (!values.sshHost.trim() || !values.sshUsername.trim()
      || !values.sshFingerprint.trim() || !values.sshPrivateKey.trim())) {
      setError("Complete every SSH field before connecting.");
      return;
    }

    setSubmitting(true);
    setError(null);

    try {
      const state = await addServer({
        name: values.name.trim(),
        host: values.host.trim(),
        port: values.port ? Number(values.port) : null,
        serviceName: values.serviceName.trim() || null,
        username: values.username.trim() || null,
        password: values.password || null,
        ssh: sshEnabled ? {
          host: values.sshHost.trim(),
          port: Number(values.sshPort || 22),
          username: values.sshUsername.trim(),
          hostFingerprint: values.sshFingerprint.trim(),
          privateKey: values.sshPrivateKey.trim(),
        } : null,
      } satisfies ServerInput);

      setValues({
        name: "",
        host: "",
        port: "1521",
        serviceName: "",
        username: "",
        password: "",
        sshHost: "",
        sshPort: "22",
        sshUsername: "",
        sshFingerprint: "",
        sshPrivateKey: "",
      });
      setSshEnabled(false);
      handleClose();
      onAdded(state);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to add server.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Dialog
      open={open}
      onClose={handleClose}
      aria-labelledby="add-server-title"
      fullWidth
      maxWidth="sm"
    >
      <DialogTitle id="add-server-title">
        Add your Oracle server
      </DialogTitle>

      <DialogContent>
        <Box sx={{ display: "grid", gap: 2, pt: 1 }}>
          <TextField
            label="Server name"
            placeholder="Development server"
            fullWidth
            value={values.name}
            onChange={(event) => setValue("name", event.target.value)}
          />

          <TextField
            label="IP address or hostname"
            placeholder="0.0.0.0"
            fullWidth
            value={values.host}
            onChange={(event) => setValue("host", event.target.value)}
          />

          <TextField
            label="Port"
            type="number"
            placeholder="1521"
            fullWidth
            value={values.port}
            onChange={(event) => setValue("port", event.target.value)}
          />

          <TextField
            label="Oracle service name"
            placeholder="ORCPDB"
            fullWidth
            value={values.serviceName}
            onChange={(event) => setValue("serviceName", event.target.value)}
          />

          <TextField
            label="Username"
            fullWidth
            value={values.username}
            onChange={(event) => setValue("username", event.target.value)}
          />

          <TextField
            label="Password"
            type="password"
            fullWidth
            value={values.password}
            onChange={(event) => setValue("password", event.target.value)}
          />

          <FormControlLabel
            control={<Switch checked={sshEnabled} onChange={(event) => setSshEnabled(event.target.checked)} />}
            label="Set up SSH access for future RMAN operations"
          />
          {sshEnabled && (
            <Box sx={{ display: "grid", gap: 2 }}>
              <Typography variant="body2" color="text.secondary">
                SSH connects to the Oracle host operating system, separate from the database connection.
                Use a trusted SHA256 host fingerprint and an unencrypted private key.
              </Typography>
              <TextField label="SSH host" value={values.sshHost}
                onChange={(event) => setValue("sshHost", event.target.value)} fullWidth />
              <TextField label="SSH port" type="number" value={values.sshPort}
                onChange={(event) => setValue("sshPort", event.target.value)} fullWidth />
              <TextField label="SSH username" value={values.sshUsername}
                onChange={(event) => setValue("sshUsername", event.target.value)} fullWidth />
              <TextField label="SSH host fingerprint" placeholder="SHA256:..."
                value={values.sshFingerprint}
                onChange={(event) => setValue("sshFingerprint", event.target.value)}
                helperText="Verify the host key on the server before entering it here." fullWidth />
              <TextField label="SSH private key" value={values.sshPrivateKey}
                onChange={(event) => setValue("sshPrivateKey", event.target.value)}
                multiline minRows={3} maxRows={7} fullWidth
                helperText="Zora encrypts this key and never returns it to the browser." />
            </Box>
          )}

          {error && (
            <Box sx={{ color: "error.main" }}>{error}</Box>
          )}
        </Box>
      </DialogContent>

      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={handleClose}>Cancel</Button>

        <Button variant="contained" onClick={handleConnect} disabled={submitting}>
          {submitting ? "Connecting…" : "Connect"}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
