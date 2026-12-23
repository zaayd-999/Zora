import { Alert, Box, Button, Paper, Skeleton, Typography } from "@mui/material";
import AddIcon from "@mui/icons-material/Add";
import type { Server } from "@/graphql/servers";
import ServerCard from "@/components/ServerCard";

type ServersCardProps = {
  servers: Server[];
  loading: boolean;
  error: string | null;
  onAddServer: () => void;
  onDeleteServer: (server: Server) => void;
  onRetry: () => void;
  onUpdated: () => void;
  searchValue?: string;
};

export default function ServersCard({
  servers,
  loading,
  error,
  onAddServer,
  onDeleteServer,
  onRetry,
  onUpdated,
  searchValue = "",
}: ServersCardProps) {
  return (
    <Paper
      component="section"
      variant="outlined"
      sx={{
        width: "100%",
        p: 3,
        borderColor: "#e4e7eb",
        borderRadius: 1,
        bgcolor: "background.paper",
      }}
    >
      <Box
        sx={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          flexWrap: "wrap",
          gap: 1.5,
        }}
      >
        <Box>
          <Typography variant="h6" sx={{ fontWeight: 600 }}>
            Servers
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Manage your server connections
          </Typography>
        </Box>

        <Button
          variant="contained"
          startIcon={<AddIcon />}
          onClick={onAddServer}
          sx={{
            bgcolor: "#ed762f",
            color: "#fff",
            fontWeight: 600,
            borderRadius: 1,
            whiteSpace: "nowrap",
            boxShadow: "none",
            "&:hover": {
              bgcolor: "#d96220",
              boxShadow: "none",
            },
          }}
        >
          Add server
        </Button>
      </Box>

      <Box
        sx={{
          mt: 2,
          display: "grid",
          gap: 2,
          gridTemplateColumns: "repeat(auto-fill, minmax(280px, 1fr))",
        }}
      >
        {loading && [0, 1, 2].map((item) => (
          <Paper key={item} variant="outlined" sx={{ p: 2, minHeight: 112 }}>
            <Skeleton width="38%" height={24} />
            <Skeleton width="70%" height={20} sx={{ mt: 1 }} />
            <Skeleton width="48%" height={18} sx={{ mt: 0.5 }} />
          </Paper>
        ))}

        {error && (
          <Alert
            severity="error"
            action={
              <Button color="inherit" size="small" onClick={onRetry}>
                Retry
              </Button>
            }
            sx={{ gridColumn: "1 / -1" }}
          >
            Unable to load servers. {error}
          </Alert>
        )}

        {!loading && !error && servers.length === 0 && (
          <Box sx={{ gridColumn: "1 / -1", py: 4, textAlign: "center" }}>
            <Typography sx={{ fontWeight: 600 }}>
              {searchValue ? "No matching servers" : "No servers yet"}
            </Typography>
            <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
              {searchValue
                ? `No server names or hosts match "${searchValue}".`
                : "Add your first Oracle server to get started."}
            </Typography>
          </Box>
        )}

        {servers.map((server) => (
          <ServerCard
            key={server.id}
            server={server}
            onDelete={onDeleteServer}
            onUpdated={onUpdated}
          />
        ))}
      </Box>

    </Paper>
  );
}
