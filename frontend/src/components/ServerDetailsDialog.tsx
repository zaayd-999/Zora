import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, Typography } from "@mui/material";
import { useEffect, useState } from "react";
import { getServer, type Server } from "@/graphql/servers";

type Props = { server: Server; onClose: () => void };

export default function ServerDetailsDialog({ server, onClose }: Props) {
  const [details, setDetails] = useState(server);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    getServer(server.id).then(value => {
      if (active) setDetails(value);
    }).catch(cause => {
      if (active) setError(cause.message);
    });
    return () => { active = false; };
  }, [server.id]);

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm"
      onClick={event => event.stopPropagation()} onKeyDown={event => event.stopPropagation()}>
      <DialogTitle>{details.name}</DialogTitle>
      <DialogContent sx={{ overflowWrap: "anywhere" }}>
        {error && <Alert severity="error">{error}</Alert>}
        <Typography>{details.host}:{details.port}/{details.serviceName}</Typography>
        <Typography>Oracle SID: {details.oracleSid ?? "Missing"}</Typography>
        <Typography>Oracle home: {details.oracleHome ?? "Missing"}</Typography>
        <Typography>Username: {details.username ?? "Missing"}</Typography>
        <Typography>SSH server: {details.sshServerId ?? "Not linked"}</Typography>
        <Typography>Last verified: {details.verifiedAt ? new Date(details.verifiedAt).toLocaleString() : "Never"}</Typography>
      </DialogContent>
      <DialogActions><Button onClick={onClose}>Close</Button></DialogActions>
    </Dialog>
  );
}
