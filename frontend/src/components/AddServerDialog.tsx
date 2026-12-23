import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, TextField } from "@mui/material";
import { useState, type FormEvent } from "react";
import { addServer, type ServerInput } from "@/graphql/servers";

const fields = [
  ["name", "Server name", 100],
  ["host", "Oracle host", 255, "[A-Za-z0-9.\\-]+"],
  ["port", "Port"],
  ["serviceName", "Service name", 128, "[A-Za-z0-9_.\\-]+"],
  ["oracleSid", "Oracle SID", 128, "[A-Za-z0-9_]+"],
  ["oracleHome", "Oracle home (absolute path)", 512, "/[A-Za-z0-9_.\\/\\-]+"],
  ["username", "Oracle username", 100, "[A-Za-z0-9_$#]+"],
  ["password", "Oracle password", 1024],
  ["sshServerId", "Existing SSH server ID (optional)", 36, "[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}"],
] as const;

type Props = { open: boolean; onClose: () => void; onAdded: () => void };

export default function AddServerDialog({ open, onClose, onAdded }: Props) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  function close() {
    setError("");
    onClose();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const value = (name: keyof ServerInput) => String(form.get(name) ?? "").trim();
    setBusy(true);
    setError("");
    try {
      await addServer({
        name: value("name"), host: value("host"), port: Number(value("port")),
        serviceName: value("serviceName"), oracleSid: value("oracleSid"),
        oracleHome: value("oracleHome"), username: value("username"),
        password: String(form.get("password")), sshServerId: value("sshServerId") || null,
      });
      close();
      onAdded();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Registration failed.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog open={open} onClose={busy ? undefined : close} fullWidth maxWidth="sm">
      <Box component="form" onSubmit={submit}>
        <DialogTitle>Register Oracle server</DialogTitle>
        <DialogContent sx={{ display: "grid", gap: 2, "&.MuiDialogContent-root": { pt: 1 } }}>
          {fields.map(([name, label, maxLength, pattern]) => (
            <TextField key={name} name={name} label={label} required={name !== "sshServerId"}
              disabled={busy} defaultValue={name === "port" ? 1521 : ""}
              type={name === "password" ? "password" : name === "port" ? "number" : "text"}
              slotProps={{ htmlInput: name === "port" ? { min: 1, max: 65535 } : { maxLength, pattern } }}
            />
          ))}
          {error && <Alert severity="error">{error}</Alert>}
        </DialogContent>
        <DialogActions>
          <Button disabled={busy} onClick={close}>Cancel</Button>
          <Button disabled={busy} variant="contained" type="submit">{busy ? "Registering..." : "Register"}</Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
