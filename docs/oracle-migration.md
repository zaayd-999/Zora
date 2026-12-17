# Oracle migration in Zora

Open **Data Pump & Migration** and select the source and destination server registrations and containers independently. A single CDB root registration can expose multiple PDBs (e.g. DEV and TEST). Direct PDB service registrations remain supported. All Oracle calls use the chosen container, registration and authenticated user's ownership scope. Only Zora administrators can execute mutations. Use a writable PDB for migration, and the CDB root for a local PDB clone. See [Oracle workspace container context](oracle-container-context.md).

## Logical migration (P0/P1)

1. Select **Export source**, choose FULL, SCHEMA, TABLE or TABLESPACE mode, an existing Oracle directory and dump/log filenames. In table mode, select one schema per job. Review the plan and confirm. Oracle runs the job asynchronously; check the selected database's job list and log.
2. If the hosts do not share the dump directory, copy every dump file to the destination. The **Copy files** tab supports verified SSH/SFTP copies when both registrations have SSH configured; manual transfer is also supported.
3. Select **Import destination**. Choose the dump(s), object selection, content, existing-table action and mappings as applicable. `TRUNCATE` and `REPLACE` can destroy existing data. Full logical import deliberately excludes tablespace creation, so prepare destination tablespaces first. Confirm the import.
4. In **Post-import checks**, compare direct object counts, invalid objects and direct grants for source and destination schemas. Select recompile on the destination only if required; Oracle-maintained and common schemas are protected. These checks are not row-level data integrity verification or effective privilege equivalence.

**Clone PDB** generates a local `CREATE PLUGGABLE DATABASE ... FROM ...` plan on an explicitly selected root connection. Supply both file conversion paths if Oracle Managed Files or server configuration does not handle placement. Optional opening follows creation; an opening error does not undo a successful clone.

## Physical migration (P2)

1. Confirm Oracle version, edition, datafile compatibility, character sets, endianness, permissions, storage, backup and transport-set dependencies. Cross-platform RMAN conversion, encrypted tablespace key migration and remote PDB cloning are not automated.
2. On the source, choose transportable tablespaces or full transportable mode. Inspect the source datafile manifest and explicitly set the selected user tablespaces `READ ONLY` during an approved maintenance window. The export checks their status and requests Oracle's transport-set validation. Full transport includes user tablespaces; SYSTEM, SYSAUX and temporary/undo files are not copied as user tablespace datafiles.
3. Export metadata, wait for completion and inspect the log. Copy the dump and each required manifest datafile. In **Copy files**, select a source file and a destination Oracle directory; copy one file per task using configured, host-verified SSH. SHA-256 is verified against the destination file; an existing destination is never overwritten. Monitor status until verified. A failed copy may leave a partial file requiring administrator cleanup. Transfer status is held in backend memory and does not survive restart.
4. On the destination, enter the absolute paths of the verified copies and select the matching transportable import mode. Preview and confirm; already registered destination datafiles are rejected. Physical migrations use serial execution and do not expose logical remaps, compression or destructive existing-table actions.
5. Inspect the Oracle log, verify the destination objects and access, and explicitly restore source tablespaces to `READ WRITE` when the approved migration plan permits. Zora does not assume that a completed export means an import or a copy has completed.

## Requirements and boundaries

Oracle credentials need permissions for the selected Data Pump operation, catalog views, directory/PDB/tablespace changes, or schema compilation as appropriate. The SSH account needs OS-level read/write access to the actual Oracle host paths. SFTP does not create OS directories or grant permissions. Ordinary Oracle errors are returned by the API; review logs for asynchronous job errors. Jobs may disappear from Oracle's active job catalog after completion, so retain the logs. No physical database change is performed merely by opening the page or requesting a preview.
