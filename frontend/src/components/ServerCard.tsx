import { Box, Chip, IconButton, Paper, Tooltip, Typography } from "@mui/material";
import { Trash2 } from "lucide-react";
import type { Server } from "@/graphql/servers";

type ServerCardProps = {
  server: Server;
  onDelete: (server: Server) => void;
};

export default function ServerCard({ server, onDelete }: ServerCardProps) {
  const isConnected = server.status === "CONNECTED";

  return (
    <Paper
      component="article"
      variant="outlined"
      role="link"
      tabIndex={0}
      onClick={() => {
        window.location.hash = "#/oracle";
      }}
      onKeyDown={(event) => {
        if (event.key === "Enter") {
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
    </Paper>
  );
}
