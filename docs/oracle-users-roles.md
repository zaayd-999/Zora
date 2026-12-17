# Oracle Users & Roles

Select an Oracle server in **Users & Roles** to view accounts, roles and direct grants. The selected registration's saved credentials need read access to `DBA_USERS`, `DBA_ROLES`, `DBA_SYS_PRIVS`, and `DBA_ROLE_PRIVS`. The directory is scoped to the connected Oracle container, not the entire CDB.

Zora administrators can lock/unlock local users, reset passwords, and grant or revoke the same five schema privileges permitted by user creation. Each edit requires the Oracle administrator password again and executes one Oracle DDL operation. Oracle-maintained, common and inherited principals, the connected account, and non-local or delegated grants are protected. Role memberships are displayed but not changed. Broad administrative and cross-schema privileges are not exposed for editing.

Use a writable PDB service to manage ordinary local users. User creation now rejects the CDB root and seed rather than enabling Oracle's internal script mode. Users marked Oracle-maintained, including any previously created using that mode, are intentionally read-only. Do not bypass this restriction.

No PostgreSQL migration is required. The `oraclePrincipals` query reads Oracle directly; the `editOraclePrincipal` mutation is admin-only and owner-scoped. Verify on a disposable Oracle database before applying changes to important accounts or roles.
