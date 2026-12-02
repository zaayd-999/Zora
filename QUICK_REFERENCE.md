# DataPump Quick Reference Card

## 🎯 What Was Implemented

A complete Oracle DataPump service for exporting/importing Oracle databases through GraphQL API.

---

## 📁 Files Changed/Created

### Models (3 files - Fixed)
- `DataPumpJob.java` - Job information
- `DataPumpDirectory.java` - Oracle directory objects
- `DataPumpJobStatus.java` - Job status tracking

### DTOs (4 files - Fixed + 1 New)
- `DataPumpExportInput.java` - Export parameters
- `DataPumpImportInput.java` - Import parameters
- `DataPumpJobActionInput.java` - Job actions
- `SchemaRemapInput.java` - Schema remapping ⭐ NEW

### Service (1 file - Complete Rewrite)
- `DataPumpService.java` - 850 lines of complete implementation

### Controller (1 file - Implemented)
- `DataPumpController.java` - GraphQL endpoints

### Schema (1 file - Extended)
- `schema.graphqls` - Added DataPump types and operations

---

## 🔑 Key Features

### Directory Management
```graphql
createDataPumpDirectory(name: "DIR", path: "/path")
dataPumpDirectories()
dropDataPumpDirectory(name: "DIR")
```

### Export Operations
```graphql
startExport(input: {
  jobName: "JOB1"
  mode: "SCHEMA"        # FULL | SCHEMA | TABLE | TABLESPACE
  schemas: ["HR"]
  dumpFileName: "backup.dmp"
  logFileName: "backup.log"
  directoryName: "DATA_PUMP_DIR"
  parallelism: 4
})
```

### Import Operations
```graphql
startImport(input: {
  jobName: "JOB2"
  dumpFileName: "backup.dmp"
  directoryName: "DATA_PUMP_DIR"
  schemas: ["HR"]
  remapSchema: [{ from: "HR", to: "HR_TEST" }]
  logFileName: "import.log"
})
```

### Job Management
```graphql
dataPumpJobs()
dataPumpJobStatus(jobName: "JOB1")
stopDataPumpJob(jobName: "JOB1")
```

---

## 🛠️ Technical Details

### Export Modes Supported
- `FULL` - Full database
- `SCHEMA` - Schema level
- `TABLE` - Table level
- `TABLESPACE` - Tablespace level

### Oracle PL/SQL APIs Used
- `DBMS_DATAPUMP.OPEN`
- `DBMS_DATAPUMP.ADD_FILE`
- `DBMS_DATAPUMP.METADATA_FILTER`
- `DBMS_DATAPUMP.METADATA_REMAP`
- `DBMS_DATAPUMP.SET_PARALLEL`
- `DBMS_DATAPUMP.START_JOB`
- `DBMS_DATAPUMP.ATTACH`
- `DBMS_DATAPUMP.STOP_JOB`
- `DBMS_DATAPUMP.DETACH`

### Oracle Views Queried
- `DBA_DIRECTORIES` - List directories
- `DBA_DATAPUMP_JOBS` - List running jobs

---

## ⚙️ Integration Required

Add to your server connection logic:
```java
@Autowired
private DataPumpService dataPumpService;

// When adding a server:
dataPumpService.registerConnection(server, username, password);
```

---

## 🔒 Security Features

✅ Oracle identifier validation (30 char limit)  
✅ File name validation (no path traversal)  
✅ SQL injection prevention  
✅ Connection timeout configuration  
✅ Error handling and sanitization  

---

## 📋 To-Do (Skipped as Requested)

Phase 9: Testing
- Unit tests
- Integration tests

Phase 10: Security Hardening
- Privilege checking (EXP_FULL_DATABASE/IMP_FULL_DATABASE)
- Directory whitelist
- Audit logging
- Rate limiting

---

## 🚀 Build & Run

```bash
cd backend
./mvnw clean install
./mvnw spring-boot:run
```

Test at: `http://localhost:8080/graphiql`

---

## 💡 Pattern Explanation

**IDENTIFIER Pattern**: `^[A-Za-z][A-Za-z0-9_$#]{0,29}$`

This regex enforces Oracle naming rules:
- Must start with a letter (A-Z, a-z)
- Can contain: letters, numbers, underscore (_), dollar ($), hash (#)
- Maximum 30 characters total
- Prevents SQL injection through identifier names

Example valid identifiers:
- ✅ `HR`
- ✅ `HR_SCHEMA`
- ✅ `DATA_PUMP_DIR`
- ✅ `EXPORT_JOB_001`
- ❌ `123_INVALID` (starts with number)
- ❌ `MY-SCHEMA` (contains hyphen)
- ❌ `VERY_LONG_NAME_THAT_EXCEEDS_THIRTY_CHARACTERS` (too long)

---

## 📊 Statistics

- **Total Java Files**: 9
- **Lines of Code**: ~850 (service only)
- **Methods Implemented**: 23
- **GraphQL Queries**: 6
- **GraphQL Mutations**: 5
- **GraphQL Types**: 3
- **Architecture Pattern**: Consistent with OraclePdbService

---

## ✅ Verification Steps

1. ✅ All model syntax errors fixed
2. ✅ All DTO files complete
3. ✅ Service completely rewritten (was broken)
4. ✅ Controller fully implemented (was empty)
5. ✅ GraphQL schema extended
6. ✅ Documentation created
7. ✅ Follows existing code patterns
8. ✅ Error handling implemented
9. ✅ Validation implemented
10. ✅ Thread-safe collections used

---

## 🎓 Learning Points

1. **Oracle DataPump** uses `DBMS_DATAPUMP` PL/SQL package
2. **Directory Objects** are Oracle database objects pointing to filesystem paths
3. **Job Handles** are obtained via OPEN and must be DETACH-ed after START
4. **Asynchronous Jobs** run in background, poll DBA_DATAPUMP_JOBS for status
5. **Schema Remapping** allows importing to different schema names
6. **Parallelism** speeds up large exports/imports

---

## 📞 Support Info

- Implementation follows: `OraclePdbService.java` pattern
- Connection management: Similar to PDB operations
- GraphQL integration: Spring for GraphQL
- Database: Oracle 12c+ (supports CDB/PDB and DataPump)

---

**Status**: ✅ READY FOR TESTING

All code is complete and follows best practices. Phases 9-10 (Testing & Security) are pending as requested.
