import {
  Alert,
  Box,
  Button,
  Card,
  CardActions,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  Divider,
  Grid,
  IconButton,
  Paper,
  TextField,
  Typography,
} from "@mui/material";
import {
  CheckCircle,
  Edit,
  Save,
  Server as ServerIcon,
  Trash2,
  XCircle,
} from "lucide-react";
import { useEffect, useState } from "react";
import Sidebar from "../components/Sidebar";
import TopBar from "../components/TopBar";
import { listServers, removeServer, updateServer } from "@/graphql/servers";
import type { Server } from "@/graphql/servers";

type ServerEdit = {
  id: string;
  name: string;
  host: string;
  port: string;
  serviceName: string;
  username: string;
  password?: string;
};

type ServerState = "CONNECTED" | "NOT_CONNECTED";

export default function ServerSettingsPage({ onLogout }: { onLogout: () => void }) {
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [servers, setServers] = useState<Server[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [editingServer, setEditingServer] = useState<ServerEdit | null>(null);
  const [deletingServer, setDeletingServer] = useState<Server | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  useEffect(() => {
    const fetchServers = async () => {
      try {
        const data = await listServers();
        setServers(data);
        setLoadError(null);
      } catch (error) {
        setLoadError(error instanceof Error ? error.message : "Failed to load servers");
      } finally {
        setLoading(false);
      }
    };
    fetchServers();
  }, []);

  const handleEditServer = (server: Server) => {
    setEditingServer({
      id: server.id,
      name: server.name,
      host: server.host ?? "",
      port: server.port?.toString() ?? "",
      serviceName: server.serviceName ?? "",
      username: server.username ?? "",
    });
  };

  const handleDeleteServer = (server: Server) => {
    setDeletingServer(server);
  };

  const handleSaveServer = async () => {
    if (!editingServer) return;

    const serverId = editingServer.id;
    const payload = {
      name: editingServer.name,
      host: editingServer.host,
      port: editingServer.port ? parseInt(editingServer.port) : undefined,
      serviceName: editingServer.serviceName,
      username: editingServer.username,
      password: editingServer.password,
    };

    try {
      await updateServer(serverId, payload);
      setToastMessage("Server updated successfully");
      setEditingServer(null);

      // Refresh server list
      const updatedServers = await listServers();
      setServers(updatedServers);
    } catch (error) {
      setToastMessage(error instanceof Error ? error.message : "Failed to update server");
    }
  };

  const handleConfirmDelete = async () => {
    if (!deletingServer) return;

    try {
      await removeServer(deletingServer.id);
      setToastMessage(`Server "${deletingServer.name}" deleted successfully`);
      setDeletingServer(null);

      // Refresh server list
      const updatedServers = await listServers();
      setServers(updatedServers);
    } catch (error) {
      setToastMessage(error instanceof Error ? error.message : "Failed to delete server");
    }
  };

  const handleCloseToast = () => {
    setToastMessage(null);
  };

  const toggleSidebar = () => {
    setIsSidebarOpen((open) => !open);
  };

  return (
    <Box>
      <TopBar
        isSidebarOpen={isSidebarOpen}
        onToggleSidebar={toggleSidebar}
        onLogout={onLogout}
        searchValue=""
        onSearchChange={() => {}}
      />

      <Box sx={{ display: "flex" }}>
        {isSidebarOpen && <Sidebar />}

        <Box
          component="main"
          sx={{
            flex: 1,
            p: { xs: 2, md: 3 },
            minWidth: 0,
            minHeight: "calc(100vh - 48px)",
            backgroundColor: (theme) =>
              theme.palette.mode === "light" ? theme.palette.grey[50] : theme.palette.grey[900],
          }}
        >
          <Box sx={{ maxWidth: 1440, mx: "auto" }}>
            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", mb: 3 }}>
              <Box>
                <Typography color="text.secondary" sx={{ fontSize: 13, mb: 0.5 }}>
                  Configuration / Server Settings
                </Typography>
                <Typography component="h1" sx={{ fontSize: { xs: 26, md: 30 }, fontWeight: 700 }}>
                  Server Settings
                </Typography>
                <Typography color="text.secondary" sx={{ mt: 0.5 }}>
                  Manage your Oracle database connections.
                </Typography>
              </Box>
            </Box>

            {loadError && <Alert severity="error" sx={{ mb: 2 }}>{loadError}</Alert>}

            {loading ? (
              <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", minHeight: 200 }}>
                <Typography color="text.secondary">Loading servers...</Typography>
              </Box>
            ) : servers.length === 0 ? (
              <Paper
                variant="outlined"
                sx={{
                  p: { xs: 4, md: 6 },
                  textAlign: "center",
                  borderColor: "#e8e5df",
                  borderRadius: 2,
                }}
              >
                <ServerIcon size={48} color="#cbd5e1" style={{ marginBottom: 16 }} />
                <Typography component="h2" sx={{ fontSize: 18, fontWeight: 600, mb: 1 }}>
                  No servers configured
                </Typography>
                <Typography color="text.secondary" sx={{ mb: 3 }}>
                  You haven't added any Oracle database servers yet. Add a server to get started.
                </Typography>
                <Button variant="contained" startIcon={<CheckCircle size={18} />}>
                  How to add a server
                </Button>
              </Paper>
            ) : (
              <Grid container spacing={2}>
                {servers.map((server) => (
                  <Grid size={{ xs: 12, md: 6, lg: 4 }} key={server.id}>
                    <ServerCard
                      server={server}
                      onEdit={() => handleEditServer(server)}
                      onDelete={() => handleDeleteServer(server)}
                    />
                  </Grid>
                ))}
              </Grid>
            )}
          </Box>
        </Box>
      </Box>

      {/* Edit Server Dialog */}
      <Dialog open={!!editingServer} onClose={() => setEditingServer(null)} maxWidth="sm" fullWidth>
        <DialogTitle>Edit Server</DialogTitle>
        <DialogContent>
          <DialogContentText sx={{ mb: 3 }}>
            Update the connection details for this Oracle database server.
          </DialogContentText>
          <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
            <TextField
              label="Server Name"
              value={editingServer?.name || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, name: e.target.value } : null))
              }
              fullWidth
              required
            />
            <TextField
              label="Host"
              value={editingServer?.host || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, host: e.target.value } : null))
              }
              fullWidth
              required
            />
            <TextField
              label="Port"
              type="number"
              value={editingServer?.port || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, port: e.target.value } : null))
              }
              fullWidth
            />
            <TextField
              label="Service Name"
              value={editingServer?.serviceName || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, serviceName: e.target.value } : null))
              }
              fullWidth
            />
            <TextField
              label="Username"
              value={editingServer?.username || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, username: e.target.value } : null))
              }
              fullWidth
              required
            />
            <TextField
              label="Password"
              type="password"
              value={editingServer?.password || ""}
              onChange={(e) =>
                setEditingServer((prev) => (prev ? { ...prev, password: e.target.value } : null))
              }
              fullWidth
              placeholder="Enter new password (leave blank to keep unchanged)"
              helperText="Leave blank to keep current password"
            />
          </Box>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setEditingServer(null)}>Cancel</Button>
          <Button onClick={handleSaveServer} variant="contained" startIcon={<Save size={18} />}>
            Save Changes
          </Button>
        </DialogActions>
      </Dialog>

      {/* Delete Confirmation Dialog */}
      <Dialog
        open={!!deletingServer}
        onClose={() => setDeletingServer(null)}
        maxWidth="xs"
        fullWidth
      >
        <DialogTitle>Delete Server</DialogTitle>
        <DialogContent>
          <DialogContentText>
            Are you sure you want to delete the server "
            <strong>{deletingServer?.name}</strong>"? This action cannot be undone.
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeletingServer(null)}>Cancel</Button>
          <Button onClick={handleConfirmDelete} variant="contained" color="error" startIcon={<Trash2 size={18} />}>
            Delete Server
          </Button>
        </DialogActions>
      </Dialog>

      {/* Toast Notification */}
      {toastMessage && (
        <Box
          sx={{
            position: "fixed",
            bottom: 16,
            right: 16,
            zIndex: 1000,
          }}
        >
          <Alert
            severity="success"
            action={
              <IconButton
                aria-label="close"
                color="inherit"
                size="small"
                onClick={handleCloseToast}
              >
                <XCircle size={16} />
              </IconButton>
            }
            sx={{ mb: 1 }}
          >
            {toastMessage}
          </Alert>
        </Box>
      )}
    </Box>
  );
}

function ServerCard({ server, onEdit, onDelete }: { server: Server; onEdit: () => void; onDelete: () => void }) {
  const getStatusColor = (status: ServerState): string => {
    return status === "CONNECTED" ? "#28a745" : "#dc3545";
  };

  return (
    <Card
      sx={{
        height: "100%",
        display: "flex",
        flexDirection: "column",
        transition: "transform 0.2s, box-shadow 0.2s",
        "&:hover": {
          transform: "translateY(-4px)",
          boxShadow: 3,
        },
      }}
    >
      <CardContent sx={{ flex: 1, pb: 2 }}>
        <Box sx={{ display: "flex", alignItems: "flex-start", justifyContent: "space-between", mb: 2 }}>
          <Box
            sx={{
              width: 40,
              height: 40,
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              bgcolor: "#e3f2fd",
              borderRadius: 1.5,
            }}
          >
            <ServerIcon size={20} color="#2196f3" />
          </Box>
          <Chip
            label={server.status}
            size="small"
            sx={{
              bgcolor: getStatusColor(server.status) === "#28a745" ? "#e8f5e9" : "#ffebee",
              color: getStatusColor(server.status),
              fontWeight: 600,
            }}
          />
        </Box>

        <Typography component="h3" sx={{ fontSize: 16, fontWeight: 600, mb: 1 }}>
          {server.name}
        </Typography>

        <Box sx={{ display: "flex", flexDirection: "column", gap: 0.5, mb: 2 }}>
          {server.host && (
            <Typography color="text.secondary" sx={{ fontSize: 13 }}>
              <span style={{ fontWeight: 500 }}>Host:</span> {server.host}
            </Typography>
          )}
          {(server.port || server.port === 0) && (
            <Typography color="text.secondary" sx={{ fontSize: 13 }}>
              <span style={{ fontWeight: 500 }}>Port:</span> {server.port}
            </Typography>
          )}
          {server.serviceName && (
            <Typography color="text.secondary" sx={{ fontSize: 13 }}>
              <span style={{ fontWeight: 500 }}>Service:</span> {server.serviceName}
            </Typography>
          )}
          {server.username && (
            <Typography color="text.secondary" sx={{ fontSize: 13 }}>
              <span style={{ fontWeight: 500 }}>User:</span> {server.username}
            </Typography>
          )}
        </Box>
      </CardContent>

      <Divider sx={{ m: 0 }} />

      <CardActions sx={{ justifyContent: "flex-end", pt: 0, px: 2, pb: 2 }}>
        <Button size="small" startIcon={<Edit size={14} />} onClick={onEdit}>
          Edit
        </Button>
        <Button
          size="small"
          color="error"
          startIcon={<Trash2 size={14} />}
          onClick={onDelete}
        >
          Delete
        </Button>
      </CardActions>
    </Card>
  );
}
