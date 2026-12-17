# Oracle workspace container context

Zora treats the registered server (host, port, service and credentials) and the current Oracle container as separate values.

## Usage

1. Register the CDB root service once.
2. Open Oracle workspace, select the registration, then select **CDB$ROOT** for CDB/PDB administration or an open application PDB for local users, roles and schema tables.
3. For Data Pump, choose the source server and PDB and destination server and PDB independently. Both endpoints may use the same registration. The same PDB is also valid for carefully planned schema remapping.
4. If a new PDB was created or opened, use **Refresh containers** to read the latest list.

Directly registered PDB services are supported as well, but only their current container is exposed. A mounted PDB must be opened using the root administration page before it can be selected for local operations. The seed is not selectable.

## Backend

The authenticated user's registration is resolved before creating any JDBC connection. Each request opens its own session. If the requested container is different, the connection manager validates the identifier, checks that the PDB is visible and open from the registered CDB root, executes `ALTER SESSION SET CONTAINER`, then rereads `SYS_CONTEXT('USERENV', 'CON_NAME')` to verify the result. It closes the session on any failure rather than continuing against the root.

Oracle itself enforces common-user `SET CONTAINER` permissions and all local privileges. Zora does not automatically grant permissions, open PDBs, or change the database user's privileges. If the root account cannot switch containers, use a suitably authorized root registration or a direct PDB service.

Dashboard, local table/user/role administration, Data Pump inventory and execution, file-transfer inventories, and post-import checks carry the selected container to the API. CDB/PDB lifecycle operations take an explicit server ID and require a root session. The workspace clears the previous page's state when its target changes. Data Pump has independent selections so changing one endpoint does not retarget the other.

When both PDBs use the same host filesystem, the same dump may already be reachable through the destination Oracle directory. A physical copy to the identical path is rejected; existing files are not overwritten.

No metadata migration is required for container selection. Integration validation against the actual Oracle database is still necessary; the unit tests use mocked JDBC sessions.
