import {
  Box,
  IconButton,
  InputBase,
  Avatar,
  Typography,
} from "@mui/material";
import LogoutIcon from "@mui/icons-material/Logout";

import SearchIcon from "@mui/icons-material/Search";
import NotificationsNoneIcon from "@mui/icons-material/NotificationsNone";
import StorageIcon from "@mui/icons-material/Storage";
import HelpOutlineIcon from "@mui/icons-material/HelpOutlineOutlined";
import MenuIcon from "@mui/icons-material/Menu";
import { getAuthSession } from "@/graphql/authSession";

interface TopBarProps {
  isSidebarOpen: boolean;
  onToggleSidebar: () => void;
  onLogout: () => void;
  searchValue: string;
  onSearchChange: (value: string) => void;
}

export default function TopBar({
  isSidebarOpen,
  onToggleSidebar,
  onLogout,
  searchValue,
  onSearchChange,
}: TopBarProps) {
  const username = getAuthSession()?.user.username ?? "User";
  return (
    <Box
      sx={{
        height: 48,
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
        px: 2,
        borderBottom: "1px solid",
        borderColor: "divider",
        bgcolor: "background.paper",
      }}
    >
      {/* Left side */}
      <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
        <IconButton
          size="small"
          onClick={onToggleSidebar}
          aria-label={isSidebarOpen ? "Hide navigation" : "Show navigation"}
          aria-expanded={isSidebarOpen}
          title={isSidebarOpen ? "Hide navigation" : "Show navigation"}
        >
          <MenuIcon fontSize="small" />
        </IconButton>
        <StorageIcon fontSize="small" />

        <Typography sx={{ fontWeight: 600 }}>
          Zora
        </Typography>
      </Box>

      {/* Right side */}
      <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
        <Box
          sx={{
            display: "flex",
            alignItems: "center",
            border: "1px solid",
            borderColor: "divider",
            borderRadius: 2,
            px: 1,
            width: 220,
          }}
        >
          <SearchIcon fontSize="small" />

          <InputBase
            aria-label="Search servers"
            placeholder="Search servers..."
            value={searchValue}
            onChange={(event) => onSearchChange(event.target.value)}
            sx={{
              ml: 1,
              flex: 1,
              fontSize: 14,
            }}
          />
        </Box>

        <IconButton size="small" aria-label="Open help" title="Help">
          <HelpOutlineIcon fontSize="small" />
        </IconButton>

        <IconButton size="small" aria-label="View notifications" title="Notifications">
          <NotificationsNoneIcon fontSize="small" />
        </IconButton>

        <IconButton size="small" onClick={onLogout} aria-label="Sign out" title="Sign out">
          <LogoutIcon fontSize="small" />
        </IconButton>

        <Avatar
          sx={{
            width: 30,
            height: 32,
            fontSize: 13,
          }}
        >
          {username.slice(0, 1).toUpperCase()}
        </Avatar>
      </Box>
    </Box>
  );
}