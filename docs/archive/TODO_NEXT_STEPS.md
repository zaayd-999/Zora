# TODO - Next Steps

## ✅ Completed
- [x] Implement DataPump service
- [x] Create all models and DTOs
- [x] Create DataPumpController
- [x] Update GraphQL schema
- [x] Create OracleConnectionManager
- [x] Create OracleValidationUtil
- [x] Refactor DataPumpService
- [x] Refactor OraclePdbService
- [x] Create comprehensive documentation

---

## 🔥 IMMEDIATE (Do Now)

### 1. Update ServerController
**File**: `backend/src/main/java/com/zora/zora/controller/ServerController.java`

**Add this import**:
```java
import com.zora.zora.service.OracleConnectionManager;
```

**Add to constructor**:
```java
private final OracleConnectionManager connectionManager;

@Autowired
public ServerController(OracleConnectionManager connectionManager, /* other params */) {
    this.connectionManager = connectionManager;
    // ... assign others
}
```

**In addServer method, add**:
```java
connectionManager.registerConnection(server, input.username(), input.password());
```

---

### 2. Build the Project
```bash
cd backend
./mvnw clean compile
```

**Expected**: Should compile without errors

**If errors**: Check for:
- Missing imports
- Wrong package names
- Typos in class names

---

### 3. Run the Backend
```bash
./mvnw spring-boot:run
```

**Expected**: Application starts successfully

---

### 4. Test Basic Functionality
Open: `http://localhost:8080/graphiql`

**Test query**:
```graphql
query {
  servers {
    id
    name
    status
  }
}
```

**Test DataPump**:
```graphql
query {
  dataPumpDirectories {
    directoryName
    directoryPath
    owner
  }
}
```

---

## 📋 SHORT TERM (This Week)

### Testing
- [ ] Test directory creation
- [ ] Test export operation with small schema
- [ ] Test import operation
- [ ] Test job status monitoring
- [ ] Test job stopping
- [ ] Verify PDB operations still work

### Bug Fixes
- [ ] Fix any issues found during testing
- [ ] Handle edge cases (empty schemas, large exports, etc.)

### Documentation
- [ ] Add code comments where needed
- [ ] Update API documentation
- [ ] Create user guide for frontend team

---

## 🚀 MEDIUM TERM (This Month)

### Testing & Quality
- [ ] Write unit tests for OracleConnectionManager
- [ ] Write unit tests for OracleValidationUtil
- [ ] Write integration tests for DataPumpService
- [ ] Add error handling tests
- [ ] Test with real Oracle database

### Security Hardening
- [ ] Add privilege checking (EXP_FULL_DATABASE, IMP_FULL_DATABASE)
- [ ] Implement directory whitelist
- [ ] Add audit logging for all operations
- [ ] Implement rate limiting
- [ ] Strengthen password requirements
- [ ] Add input sanitization for all fields

### Performance
- [ ] Consider connection pooling (HikariCP)
- [ ] Add job history cleanup (auto-delete old jobs)
- [ ] Optimize query performance
- [ ] Add caching for directory listings

---

## 🎯 LONG TERM (Future Enhancements)

### Features
- [ ] Real-time job progress tracking
- [ ] Log file viewing through API
- [ ] File management (list/delete dump files)
- [ ] Scheduled exports/imports
- [ ] Support for COMPRESSION parameter
- [ ] Support for ENCRYPTION parameter
- [ ] Support for network imports (database links)
- [ ] Support for TRANSPORTABLE_TABLESPACE mode
- [ ] Email notifications on job completion
- [ ] Job history persistence to database

### UI/UX
- [ ] Frontend components for DataPump operations
- [ ] Visual job progress indicator
- [ ] Drag-and-drop schema selection
- [ ] Export/import wizards
- [ ] Job history dashboard

### Monitoring
- [ ] Metrics collection (job counts, durations, sizes)
- [ ] Performance monitoring
- [ ] Error rate tracking
- [ ] Alerting system

---

## 📝 Notes

### Important Reminders
- Always test in development environment first
- Backup database before import operations
- Monitor disk space when creating exports
- Large exports/imports can take significant time
- DataPump operations require proper Oracle privileges

### Known Limitations
- Job progress tracking is basic (state only)
- No log file retrieval through API yet
- No automatic cleanup of old dump files
- Connection pooling not implemented
- Single Oracle server support (can be extended)

---

## 🐛 Issues to Watch For

### During Testing
- Connection timeout issues with large exports
- Memory usage with many concurrent jobs
- Directory permission errors
- Schema name case sensitivity
- Invalid file names causing failures

### In Production
- Disk space exhaustion
- Long-running jobs blocking resources
- Failed jobs leaving partial dump files
- Concurrent job conflicts
- Network interruptions during operations

---

## 📞 Contact & Support

If you encounter issues:
1. Check backend logs first
2. Review Oracle alert.log
3. Verify user privileges in Oracle
4. Test DataPump manually in SQL*Plus
5. Check documentation in markdown files

---

## ✨ Quick Commands Reference

### Build & Run
```bash
# Clean build
cd backend
./mvnw clean compile

# Run tests
./mvnw test

# Package
./mvnw package

# Run application
./mvnw spring-boot:run

# Skip tests
./mvnw package -DskipTests
```

### Oracle Privilege Check
```sql
-- Check if user has DataPump privileges
SELECT * FROM DBA_SYS_PRIVS 
WHERE GRANTEE = 'YOUR_USER' 
  AND PRIVILEGE IN ('EXP_FULL_DATABASE', 'IMP_FULL_DATABASE');

-- Grant privileges if needed
GRANT EXP_FULL_DATABASE TO your_user;
GRANT IMP_FULL_DATABASE TO your_user;
```

### Create Test Directory
```sql
-- Create directory in Oracle
CREATE DIRECTORY TEST_DIR AS '/u01/app/oracle/admin/dumps';

-- Grant permissions
GRANT READ, WRITE ON DIRECTORY TEST_DIR TO your_user;
```

---

## 🎯 Success Metrics

Track these to measure success:
- [ ] Zero compilation errors
- [ ] All tests passing
- [ ] Successful export operation
- [ ] Successful import operation
- [ ] No regression in PDB operations
- [ ] Clean code (no duplicates)
- [ ] Performance acceptable (<1s for queries, reasonable for operations)

---

**Priority Order**:
1. 🔥 Update ServerController (CRITICAL)
2. 🔥 Build project (CRITICAL)
3. 🔥 Test basic functionality (CRITICAL)
4. 📋 Write tests (HIGH)
5. 🚀 Security hardening (MEDIUM)
6. 🎯 Feature enhancements (LOW)

**Current Status**: Ready for integration and testing! 🚀
