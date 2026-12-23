import { Alert, Box, Button, MenuItem, TextField } from '@mui/material';
import { useEffect, useState } from 'react';
import { getContainers, type ContainerCatalog, type OracleTarget } from '@/graphql/containers';
import type { Server } from '@/graphql/servers';

export default function OracleTargetSelect({label, servers, value, onChange, applicationOnly=false}: {
  label: string; servers: Server[]; value: OracleTarget; onChange: (target: OracleTarget) => void; applicationOnly?: boolean;
}) {
  const [result, setResult] = useState<{id:string; catalog:ContainerCatalog} | null>(null);
  const [failure,setFailure] = useState<{id:string; message:string} | null>(null);
  const [refresh,setRefresh] = useState(0);
  const catalog = result?.id===value.serverId ? result.catalog : null;
  const error = failure?.id===value.serverId ? failure.message : '';
  useEffect(()=>{
    if (!value.serverId) return;
    let current=true;
    getContainers(value.serverId).then(c=>{if(current){setResult({id:value.serverId,catalog:c});setFailure(null);}})
      .catch(e=>{if(current){setResult(null);setFailure({id:value.serverId,message:e instanceof Error?e.message:'Container discovery failed.'});}});
    return ()=>{current=false;};
  },[value.serverId,refresh]);
  const options = catalog?.containers.filter(c=>c.name!=='PDB$SEED'&&(!applicationOnly||c.name!=='CDB$ROOT')) ?? [];
  return <Box sx={{display:'grid',gap:1.25,minWidth:0}}>
    <TextField select fullWidth size="small" label={label+' server'} value={value.serverId} onChange={e=>onChange({serverId:e.target.value,container:''})}>
      <MenuItem value="">Select server</MenuItem>
      {servers.map(s=><MenuItem key={s.id} value={s.id}>{s.name} · {s.host}:{s.port??1521}/{s.serviceName}</MenuItem>)}
    </TextField>
    <TextField select fullWidth size="small" label={label+' container'} disabled={!catalog} value={options.some(c=>c.name===value.container)?value.container:''}
      helperText={value.serverId&&!catalog&&!error?'Discovering Oracle containers…':catalog?'Registered service: '+catalog.current:undefined}
      onChange={e=>onChange({...value,container:e.target.value})}>
      <MenuItem value="">Select container</MenuItem>
      {options.map(c=><MenuItem key={c.name} value={c.name} disabled={!['ROOT','CONNECTED','READ WRITE','READ ONLY'].includes(c.openMode)}>{c.name} · {c.openMode}</MenuItem>)}
    </TextField>
    {error&&<Alert severity="error" action={<Button size="small" onClick={()=>setRefresh(n=>n+1)}>Retry</Button>}>{error}</Alert>}
    {catalog&&options.length===0&&<Alert severity="info">No application PDB is visible on this registration. Open a PDB from Databases &amp; PDBs and refresh.</Alert>}
    {catalog&&<Button size="small" sx={{justifySelf:'start'}} onClick={()=>{onChange({...value,container:''});setResult(null);setRefresh(n=>n+1);}}>Refresh containers</Button>}
  </Box>;
}
