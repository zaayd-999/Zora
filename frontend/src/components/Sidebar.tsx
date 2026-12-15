import { Box, List, ListItemButton, ListItemIcon, ListItemText } from "@mui/material";
import { Server, Settings } from "lucide-react";

function Sidebar() {
  const currentHash = window.location.hash || "#/";

  const handleNavigate = (hash: string) => {
    window.location.hash = hash;
  };

  return (
    <Box
      component="aside"
      sx={{
        width: 224,
        flexShrink: 0,
        minHeight: "calc(100vh - 48px)",
        borderRight: "1px solid",
        borderColor: "divider",
        bgcolor: "background.paper",
        py: 2,
      }}
    >
      <Box component="nav" aria-label="Main navigation">
        <List disablePadding sx={{ px: 1.5, display: "grid", gap: 0.5 }}>
          <ListItemButton
            selected={currentHash === "#/" || currentHash === ""}
            onClick={() => handleNavigate("#/")}
            sx={{
              minHeight: 42,
              borderRadius: 1,
              color: currentHash === "#/" || currentHash === "" ? "#d96220" : "text.secondary",
              "&.Mui-selected": { bgcolor: "#fff1e8" },
              "&.Mui-selected:hover": { bgcolor: "#ffeadc" },
              "&:hover": { bgcolor: "action.hover" },
            }}
          >
            <ListItemIcon sx={{ minWidth: 36, color: "inherit" }}>
              <Server size={18} strokeWidth={1.8} />
            </ListItemIcon>
            <ListItemText
              primary="Servers"
              slotProps={{ primary: { sx: { fontSize: 14, fontWeight: currentHash === "#/" || currentHash === "" ? 600 : 400 } } }}
            />
          </ListItemButton>
          <ListItemButton
            selected={currentHash === "#/settings"}
            onClick={() => handleNavigate("#/settings")}
            sx={{
              minHeight: 42,
              borderRadius: 1,
              color: currentHash === "#/settings" ? "#d96220" : "text.secondary",
              "&.Mui-selected": { bgcolor: "#fff1e8" },
              "&.Mui-selected:hover": { bgcolor: "#ffeadc" },
              "&:hover": { bgcolor: "action.hover", color: "text.primary" },
            }}
          >
            <ListItemIcon sx={{ minWidth: 36, color: "inherit" }}>
              <Settings size={18} strokeWidth={1.8} />
            </ListItemIcon>
            <ListItemText
              primary="Server settings"
              slotProps={{ primary: { sx: { fontSize: 14, fontWeight: currentHash === "#/settings" ? 600 : 400 } } }}
            />
          </ListItemButton>
        </List>
      </Box>
    </Box>
  );
}

export default Sidebar;