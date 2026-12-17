import { Alert, Box, Button, Chip, IconButton, Paper, Tooltip, Typography } from "@mui/material";
import { useState } from "react";
import { Trash2 } from "lucide-react";
import type { Server } from "@/graphql/servers";
import { testServerSsh } from "@/graphql/servers";
import SshSettingsDialog from "@/components/SshSettingsDialog";

type ServerCardProps = {
  server: Server;
  onDelete: (server: Server) => void;
  onUpdated: () => void;
};

export default function ServerCard({ server, onDelete, onUpdated }: ServerCardProps) {
  const isConnected = server.status === "CONNECTED";
  const [sshOpen, setSshOpen] = useState(false);
  const [testing, setTesting] = useState(false);
  const [sshResult, setSshResult] = useState<{ connected: boolean; message: string } | null>(null);

  async function testSsh() {
    setTesting(true);
    setSshResult(null);
    try {
      setSshResult(await testServerSsh(server.id));
    } catch (cause) {
      setSshResult({ connected: false, message: cause instanceof Error ? cause.message : "SSH test failed." });
    } finally {
      setTesting(false);
    }
  }

  return (
    <Paper
      component="article"
      variant="outlined"
      role="link"
      tabIndex={0}
      onClick={() => {
        sessionStorage.setItem("zora.activeOracleRegistration", server.id);
        window.location.hash = "#/oracle";
      }}
      onKeyDown={(event) => {
        if (event.key === "Enter") {
          sessionStorage.setItem("zora.activeOracleRegistration", server.id);
        window.location.hash = "#/oracle";
        }
      }}
      sx={{
        p: 2,
        borderColor: "#e4e7eb",
        borderRadius: 1,
        bgcolor: "background.paper",
        display: "grid",
        gap: 0.5,
        cursor: "pointer",
        "&:hover": { borderColor: "primary.main" },
        "&:focus-visible": { outline: "2px solid", outlineColor: "primary.main" },
      }}
    >
      <Box
        sx={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 1,
        }}
      >
        <Typography variant="subtitle1" sx={{ fontWeight: 600 }}>
          {server.name}
        </Typography>

        <Box sx={{ display: "flex", alignItems: "center", gap: 0.5 }}>
          <Chip
            size="small"
            label={isConnected ? "Connected" : "Not connected"}
            color={isConnected ? "success" : "error"}
            variant="filled"
          />
          <Tooltip title={`Delete ${server.name}`}>
            <IconButton
              size="small"
              color="error"
              aria-label={`Delete ${server.name}`}
              onClick={(event) => {
                event.stopPropagation();
                onDelete(server);
              }}
              onKeyDown={(event) => event.stopPropagation()}
            >
              <Trash2 size={18} />
            </IconButton>
          </Tooltip>
        </Box>
      </Box>

      <Typography variant="body2" color="text.secondary">
        {server.host}
        {server.port ? `:${server.port}` : ""}
      </Typography>

      {server.serviceName && (
        <Typography variant="caption" color="text.secondary">
          Service: {server.serviceName}
        </Typography>
      )}
      <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap", mt: 1 }}>
        <Chip size="small" variant="outlined" label={server.sshConfigured ? "SSH configured" : "SSH not configured"} />
        <Button size="small" onKeyDown={(event) => event.stopPropagation()}
          onClick={(event) => { event.stopPropagation(); setSshOpen(true); }}>
          SSH settings
        </Button>
        {server.sshConfigured && (
          <Button size="small" disabled={testing} onKeyDown={(event) => event.stopPropagation()}
            onClick={(event) => { event.stopPropagation(); void testSsh(); }}>
            {testing ? "Testing SSH…" : "Test SSH"}
          </Button>
        )}
      </Box>
      {sshResult && <Alert severity={sshResult.connected ? "success" : "error"} onClick={(event) => event.stopPropagation()}>
        {sshResult.message}
      </Alert>}
      <SshSettingsDialog server={server} open={sshOpen} onClose={() => setSshOpen(false)}
        onSaved={() => { setSshResult(null); onUpdated(); }} />
    </Paper>
  );
}
