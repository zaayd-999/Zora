import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Divider,
  FormControl,
  FormControlLabel,
  FormGroup,
  FormHelperText,
  FormLabel,
  MenuItem,
  Paper,
  TextField,
  Typography,
} from "@mui/material";
import { Database, KeyRound, Plus, ShieldCheck, UserPlus, Users } from "lucide-react";
import { useEffect, useState, type FormEvent } from "react";
import { createOracleTable, createOracleUser } from "@/graphql/administration";
import { listServers, type Server } from "@/graphql/servers";

type Tab = "table" | "user";
type Column = { name: string; dataType: string };

const tableTypes = ["NUMBER", "VARCHAR2(255)", "DATE", "TIMESTAMP", "CLOB"];
const userPrivileges = [
  "CREATE TABLE",
  "CREATE VIEW",
  "CREATE SEQUENCE",
  "CREATE PROCEDURE",
  "CREATE TRIGGER",
];
const isOracleIdentifier = (value: string) => /^[A-Za-z][A-Za-z0-9_]{0,29}$/.test(value);

export default function AdministrationPage({ initialTab = "table" }: { initialTab?: Tab }) {
  const [tab, setTab] = useState<Tab>(initialTab);
  const [servers, setServers] = useState<Server[]>([]);
  const [serverId, setServerId] = useState("");
  const [adminPassword, setAdminPassword] = useState("");
  const [loadingServers, setLoadingServers] = useState(true);
  const [serverError, setServerError] = useState<string | null>(null);

  useEffect(() => {
    let current = true;
    listServers()
      .then((items) => {
        if (!current) return;
        setServers(items);
        setServerId((selected) =>
          items.some((server) => server.id === selected) ? selected : items[0]?.id ?? "",
        );
      })
      .catch((error: unknown) => {
        if (current) {
          setServerError(error instanceof Error ? error.message : "Could not load Oracle servers.");
        }
      })
      .finally(() => {
        if (current) setLoadingServers(false);
      });
    return () => {
      current = false;
    };
  }, []);

  const selectedServer = servers.find((server) => server.id === serverId);

  if (initialTab === "user") {
    return (
      <Box component="main" sx={{ flex: 1, minWidth: 0, px: { xs: 2, md: 3, lg: 4 }, py: 3, color: "#202124" }}>
        <Box sx={{ maxWidth: 1440, mx: "auto" }}>
          <Typography color="text.secondary" sx={{ fontSize: 13, mb: 0.75 }}>
            Oracle workspace / Database management / Users &amp; Roles
          </Typography>
          <Box
            sx={{
              display: "flex",
              alignItems: { xs: "flex-start", sm: "center" },
              justifyContent: "space-between",
              flexWrap: "wrap",
              gap: 1.5,
              mb: 3,
            }}
          >
            <Box>
              <Typography component="h1" sx={{ fontSize: { xs: 26, md: 30 }, fontWeight: 700 }}>
                Users &amp; Roles
              </Typography>
              <Typography color="text.secondary" sx={{ mt: 0.5 }}>
                Create database accounts and grant only the access they need.
              </Typography>
            </Box>
            <Chip
              icon={<ShieldCheck size={16} />}
              label="Least-privilege workflow"
              sx={{ bgcolor: "#edf7f0", color: "#28633d", fontWeight: 600 }}
            />
          </Box>

          {serverError && <Alert severity="error" sx={{ mb: 2 }}>{serverError}</Alert>}

          <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, borderColor: "#e8e5df", borderRadius: 2 }}>
            <Box sx={{ display: "flex", alignItems: "center", gap: 1.25 }}>
              <Box
                sx={{
                  width: 38,
                  height: 38,
                  display: "grid",
                  placeItems: "center",
                  color: "#bd4937",
                  bgcolor: "#fff0eb",
                  borderRadius: 1.5,
                }}
              >
                <Database size={18} />
              </Box>
              <Box>
                <Typography component="h2" sx={{ fontSize: 16, fontWeight: 700 }}>
                  Target database
                </Typography>
                <Typography color="text.secondary" sx={{ fontSize: 13 }}>
                  {selectedServer
                    ? `${selectedServer.name} · ${selectedServer.host}:${selectedServer.port ?? 1521}`
                    : "Choose the Oracle instance where the account will be created."}
                </Typography>
              </Box>
            </Box>
            <Box
              sx={{
                display: "grid",
                gridTemplateColumns: { xs: "1fr", md: "minmax(0, 1fr) minmax(0, 1fr)" },
                gap: 2,
                mt: 2.5,
              }}
            >
              <TextField
                select
                fullWidth
                label="Oracle server"
                value={serverId}
                onChange={(event) => {
                  setServerId(event.target.value);
                  setAdminPassword("");
                }}
                disabled={loadingServers || servers.length === 0}
                helperText="Select the database that will own this account."
              >
                {servers.map((server) => (
                  <MenuItem key={server.id} value={server.id}>
                    {server.name} — {server.host}:{server.port ?? 1521}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                fullWidth
                type="password"
                label="Administrator password"
                value={adminPassword}
                onChange={(event) => setAdminPassword(event.target.value)}
                autoComplete="current-password"
                helperText="Re-entered for this operation only; it is not saved by the page."
              />
            </Box>
            {!loadingServers && servers.length === 0 && !serverError && (
              <Alert severity="info" sx={{ mt: 2 }}>
                Add an Oracle server before creating a database user.
              </Alert>
            )}
          </Paper>

          <Box
            sx={{
              display: "grid",
              gridTemplateColumns: { xs: "1fr", lg: "minmax(0, 1.45fr) minmax(300px, 0.85fr)" },
              gap: 2.5,
              mt: 2.5,
              alignItems: "start",
            }}
          >
            <Paper variant="outlined" sx={{ p: { xs: 2, md: 3 }, borderColor: "#e8e5df", borderRadius: 2 }}>
              <CreateUserForm
                serverId={serverId}
                adminPassword={adminPassword}
                serverName={selectedServer?.name ?? ""}
                compact
              />
            </Paper>

            <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, borderColor: "#e8e5df", borderRadius: 2 }}>
              <Box sx={{ display: "flex", alignItems: "center", gap: 1, mb: 1 }}>
                <ShieldCheck size={18} color="#28633d" />
                <Typography component="h2" sx={{ fontSize: 16, fontWeight: 700 }}>
                  Privilege policy
                </Typography>
              </Box>
              <Typography color="text.secondary" sx={{ fontSize: 13, mb: 2 }}>
                Access is explicit and scoped to the new account.
              </Typography>

              <Box sx={{ p: 1.5, bgcolor: "#f6f5f2", border: "1px solid #eeeae4", borderRadius: 1.5 }}>
                <Typography sx={{ fontSize: 11, fontWeight: 700, letterSpacing: 0.5, color: "#777", mb: 0.75 }}>
                  REQUIRED TO SIGN IN
                </Typography>
                <Chip size="small" icon={<KeyRound size={14} />} label="CREATE SESSION" sx={{ fontWeight: 600 }} />
              </Box>

              <Typography sx={{ fontSize: 12, fontWeight: 700, mt: 2, mb: 1 }}>
                Optional schema privileges
              </Typography>
              <Box sx={{ display: "flex", flexWrap: "wrap", gap: 0.75 }}>
                {userPrivileges.map((privilege) => (
                  <Chip key={privilege} size="small" label={privilege} variant="outlined" />
                ))}
              </Box>

              <Divider sx={{ my: 2 }} />
              <Typography sx={{ fontSize: 12, fontWeight: 700, mb: 0.5 }}>
                Not available here
              </Typography>
              <Typography color="text.secondary" sx={{ fontSize: 13, lineHeight: 1.6 }}>
                Cross-schema <code>ANY</code> privileges and administrative roles such as <code>DBA</code> are intentionally excluded.
              </Typography>
            </Paper>
          </Box>

          <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 }, mt: 2.5, borderColor: "#e8e5df", borderRadius: 2 }}>
            <Box
              sx={{
                display: "flex",
                flexDirection: { xs: "column", sm: "row" },
                alignItems: { xs: "flex-start", sm: "center" },
                justifyContent: "space-between",
                gap: 1.25,
                mb: 1.5,
              }}
            >
              <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
                <Users size={18} color="#62656c" />
                <Typography component="h2" sx={{ fontSize: 16, fontWeight: 700 }}>
                  Existing users &amp; roles
                </Typography>
              </Box>
              <Chip size="small" label="Directory unavailable" variant="outlined" />
            </Box>
            <Divider sx={{ mb: 1.5 }} />
            <Typography color="text.secondary" sx={{ fontSize: 13, lineHeight: 1.6 }}>
              The current backend supports creating users, but does not yet expose existing user and role listings or editing.
            </Typography>
          </Paper>
        </Box>
      </Box>
    );
  }

  return (
    <Box component="main" sx={{ flex: 1, minWidth: 0, p: { xs: 3, lg: 6 }, color: "#202124" }}>
      <Typography color="text.secondary" sx={{ fontSize: 13, mb: 1 }}>
        Oracle workspace / Administration
      </Typography>
      <Typography component="h1" sx={{ fontSize: 30, fontWeight: 600, mb: 1 }}>
        Administration
      </Typography>
      <Typography color="text.secondary" sx={{ mb: 3 }}>
        Create schema tables and database users on a connected Oracle service.
      </Typography>

      <Paper variant="outlined" sx={{ p: { xs: 2, md: 3 }, borderRadius: 2 }}>
        {serverError && <Alert severity="error" sx={{ mb: 2 }}>{serverError}</Alert>}
        <TextField
          select
          fullWidth
          label="Oracle server"
          value={serverId}
          onChange={(event) => {
            setServerId(event.target.value);
            setAdminPassword("");
          }}
          disabled={loadingServers || servers.length === 0}
          sx={{ mb: 3 }}
        >
          {servers.map((server) => (
            <MenuItem key={server.id} value={server.id}>
              {server.name} — {server.host}:{server.port ?? 1521}
            </MenuItem>
          ))}
        </TextField>
        <TextField
          fullWidth
          type="password"
          label="Re-enter Oracle administrator password"
          value={adminPassword}
          onChange={(event) => setAdminPassword(event.target.value)}
          autoComplete="current-password"
          helperText="Used only to authorize this operation and is not saved by the page."
          sx={{ mb: 3 }}
        />

        {!loadingServers && servers.length === 0 && !serverError && (
          <Alert severity="info" sx={{ mb: 2 }}>
            Add an Oracle server before creating tables or users.
          </Alert>
        )}

        <Box role="tablist" aria-label="Administration actions" sx={{ display: "flex", gap: 1, mb: 3 }}>
          <Button
            role="tab"
            aria-selected={tab === "table"}
            onClick={() => setTab("table")}
            startIcon={<Plus size={16} />}
            sx={{ textTransform: "none", color: tab === "table" ? "#bd4937" : "#62656c", bgcolor: tab === "table" ? "#fff0eb" : "transparent" }}
          >
            Create table
          </Button>
          <Button
            role="tab"
            aria-selected={tab === "user"}
            onClick={() => setTab("user")}
            startIcon={<UserPlus size={16} />}
            sx={{ textTransform: "none", color: tab === "user" ? "#bd4937" : "#62656c", bgcolor: tab === "user" ? "#fff0eb" : "transparent" }}
          >
            Create user
          </Button>
        </Box>

        {tab === "table" ? (
          <CreateTableForm
            serverId={serverId}
            adminPassword={adminPassword}
            serverName={selectedServer?.name ?? ""}
          />
        ) : (
          <CreateUserForm
            serverId={serverId}
            adminPassword={adminPassword}
            serverName={selectedServer?.name ?? ""}
          />
        )}
      </Paper>
    </Box>
  );
}

function CreateTableForm({
  serverId,
  adminPassword,
  serverName,
}: {
  serverId: string;
  adminPassword: string;
  serverName: string;
}) {
  const [tableName, setTableName] = useState("");
  const [columns, setColumns] = useState<Column[]>([{ name: "id", dataType: "NUMBER" }]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const columnsValid =
    columns.length > 0 &&
    columns.length <= 50 &&
    columns.every((column) => isOracleIdentifier(column.name) && tableTypes.includes(column.dataType)) &&
    new Set(columns.map((column) => column.name.toUpperCase())).size === columns.length;
  const valid = Boolean(serverId && adminPassword) && isOracleIdentifier(tableName) && columnsValid;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!valid) return;
    setSubmitting(true);
    setError(null);
    setSuccess(null);
    try {
      const result = await createOracleTable(serverId, tableName, columns, adminPassword);
      setSuccess(`Table ${result.tableName} was created on ${serverName}.`);
      setTableName("");
      setColumns([{ name: "id", dataType: "NUMBER" }]);
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : "Table creation failed.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Box component="form" onSubmit={submit}>
      <Typography component="h2" sx={{ fontSize: 18, fontWeight: 600, mb: 2 }}>
        Create schema table
      </Typography>
      <Alert severity="info" sx={{ mb: 2 }}>
        The selected Oracle account must have CREATE TABLE privilege. Tables are created in that account&apos;s current schema.
      </Alert>
      <TextField
        fullWidth
        label="Table name"
        value={tableName}
        onChange={(event) => setTableName(event.target.value)}
        error={tableName.length > 0 && !isOracleIdentifier(tableName)}
        helperText="Start with a letter; use letters, numbers or underscores (up to 30 characters)."
        sx={{ mb: 3 }}
      />
      <Typography sx={{ fontWeight: 600, mb: 1.5 }}>Columns</Typography>
      {columns.map((column, index) => (
        <Box key={index} sx={{ display: "flex", gap: 1.5, mb: 1.5, flexWrap: "wrap" }}>
          <TextField
            label="Column name"
            value={column.name}
            error={column.name.length > 0 && !isOracleIdentifier(column.name)}
            onChange={(event) => {
              const name = event.target.value;
              setColumns((current) => current.map((item, columnIndex) =>
                columnIndex === index ? { ...item, name } : item,
              ));
            }}
            sx={{ flex: 1, minWidth: 160 }}
          />
          <TextField
            select
            label="Data type"
            value={column.dataType}
            onChange={(event) => {
              const dataType = event.target.value;
              setColumns((current) => current.map((item, columnIndex) =>
                columnIndex === index ? { ...item, dataType } : item,
              ));
            }}
            sx={{ minWidth: 180 }}
          >
            {tableTypes.map((dataType) => (
              <MenuItem key={dataType} value={dataType}>{dataType}</MenuItem>
            ))}
          </TextField>
          <Button
            type="button"
            disabled={columns.length === 1}
            onClick={() => setColumns((current) => current.filter((_, columnIndex) => columnIndex !== index))}
          >
            Remove
          </Button>
        </Box>
      ))}
      <Button
        type="button"
        startIcon={<Plus size={16} />}
        disabled={columns.length >= 50}
        onClick={() => setColumns((current) => [...current, { name: "", dataType: "VARCHAR2(255)" }])}
        sx={{ mb: 2, textTransform: "none" }}
      >
        Add column
      </Button>
      {!columnsValid && columns.length > 1 && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Column names must be valid and unique. A table can have at most 50 columns.
        </Alert>
      )}
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}
      <Button type="submit" variant="contained" disabled={!valid || submitting} sx={{ textTransform: "none" }}>
        {submitting ? "Creating table…" : "Create table"}
      </Button>
    </Box>
  );
}

function CreateUserForm({
  serverId,
  adminPassword,
  serverName,
  compact = false,
}: {
  serverId: string;
  adminPassword: string;
  serverName: string;
  compact?: boolean;
}) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [privileges, setPrivileges] = useState<string[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [successSeverity, setSuccessSeverity] = useState<"success" | "warning">("success");
  const usernameValid = isOracleIdentifier(username);
  const passwordValid = password.length >= 4 ;
  const valid = Boolean(serverId && adminPassword) && usernameValid && passwordValid && password === confirmPassword;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!valid) return;
    setSubmitting(true);
    setError(null);
    setSuccess(null);
    try {
      const result = await createOracleUser(serverId, username, password, adminPassword, privileges);
      setSuccess(`${result.message} ${result.sessionAccessGranted ? `Created on ${serverName}.` : ""}`);
      setSuccessSeverity(
        result.sessionAccessGranted && result.failedPrivileges.length === 0 ? "success" : "warning",
      );
      setUsername("");
      setPassword("");
      setConfirmPassword("");
      setPrivileges([]);
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : "User creation failed.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Box component="form" onSubmit={submit}>
      <Typography component="h2" sx={{ fontSize: 18, fontWeight: 600, mb: 2 }}>
        Create database user
      </Typography>
      {!compact && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          The selected Oracle account must be allowed to create users and grant CREATE SESSION plus the selected privileges. Optional privileges are limited to this user&apos;s schema.
        </Alert>
      )}
      <Box
        sx={{
          display: "grid",
          gridTemplateColumns: { xs: "1fr", sm: "minmax(0, 1fr) minmax(0, 1fr)" },
          gap: 2,
          maxWidth: 720,
        }}
      >
        <TextField
          label="Username"
          value={username}
          onChange={(event) => setUsername(event.target.value)}
          error={username.length > 0 && !usernameValid}
          helperText="Start with a letter; use letters, numbers or underscores (up to 30 characters)."
          autoComplete="off"
          sx={{ gridColumn: { xs: "auto", sm: "1 / -1" } }}
        />
        <TextField
          label="Password"
          type="password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          error={password.length > 0 && !passwordValid}
          helperText="Use at least 4 characters and avoid control characters."
          autoComplete="new-password"
        />
        <TextField
          label="Confirm password"
          type="password"
          value={confirmPassword}
          onChange={(event) => setConfirmPassword(event.target.value)}
          error={confirmPassword.length > 0 && password !== confirmPassword}
          helperText={confirmPassword.length > 0 && password !== confirmPassword ? "Passwords do not match." : ""}
          autoComplete="new-password"
        />
      </Box>
      <FormControl component="fieldset" sx={{ mt: 2 }}>
        <FormLabel component="legend">Additional privileges</FormLabel>
        <FormGroup sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" }, mt: 0.5 }}>
          {userPrivileges.map((privilege) => (
            <FormControlLabel
              key={privilege}
              control={
                <Checkbox
                  checked={privileges.includes(privilege)}
                  onChange={(event) => {
                    setPrivileges((current) =>
                      event.target.checked
                        ? [...current, privilege]
                        : current.filter((item) => item !== privilege),
                    );
                  }}
                />
              }
              label={privilege}
            />
          ))}
        </FormGroup>
        <FormHelperText>
          CREATE SESSION is mandatory. Avoid broad cross-schema or administrative privileges.
        </FormHelperText>
      </FormControl>
      {error && <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>}
      {success && <Alert severity={successSeverity} sx={{ mt: 2 }}>{success}</Alert>}
      <Button
        type="submit"
        variant="contained"
        disabled={!valid || submitting}
        startIcon={<UserPlus size={16} />}
        sx={{ mt: 2, textTransform: "none" }}
      >
        {submitting ? "Creating user…" : "Create user"}
      </Button>
    </Box>
  );
}
