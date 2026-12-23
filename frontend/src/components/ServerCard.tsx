import { Alert, Box, Button, Chip, IconButton, Paper, Tooltip, Typography } from "@mui/material";
import { useState } from "react";
import { Trash2 } from "lucide-react";
import type { Server } from "@/graphql/servers";
import { verifyServer } from "@/graphql/servers";
import ServerDetailsDialog from "@/components/ServerDetailsDialog";

type ServerCardProps = {
  server: Server;
  onDelete: (server: Server) => void;
  onUpdated: () => void;
};

export default function ServerCard({ server, onDelete, onUpdated }: ServerCardProps) {
  const verified = server.status === "VERIFIED";
  const [detailsOpen, setDetailsOpen] = useState(false);
  const [testing, setTesting] = useState(false);
  const [error, setError] = useState("");

  async function verify() {
    setTesting(true);
    setError("");
    try {
      await verifyServer(server.id);
      onUpdated();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Verification failed.");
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
            label={verified ? "Verified" : "Pending setup"}
            color={verified ? "success" : "warning"}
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
        <Button size="small" onKeyDown={event => event.stopPropagation()}
          onClick={event => { event.stopPropagation(); setDetailsOpen(true); }}>
          Details
        </Button>
        {server.oracleSid && server.oracleHome ? (
          <Button size="small" disabled={testing} onKeyDown={event => event.stopPropagation()}
            onClick={event => { event.stopPropagation(); void verify(); }}>
            {testing ? "Verifying..." : "Verify connection"}
          </Button>
        ) : <Typography variant="caption">Legacy profile ? SID or Oracle home missing</Typography>}
      </Box>
      {error && <Alert severity="error">{error}</Alert>}
      {detailsOpen && <ServerDetailsDialog server={server} onClose={() => setDetailsOpen(false)} />}
    </Paper>
  );
}
