package com.zora.zora.database.oracle.datapump;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;
import jakarta.validation.Validation;
import java.sql.*;
import java.util.*;

public class OracleDataPumpLifecycleDemo {
    private static final String OWNER = "ZORA_TEST";
    private static final String RUN = Long.toString(System.currentTimeMillis(),36).toUpperCase(Locale.ROOT);
    private static String STOP = "ZL_STOP_"+RUN;
    private static final String KILL = "ZL_KILL_"+RUN;
    private static OracleDatabaseService db;
    private static OracleDataPumpService pump;
    private static final Map<String,String> results = new LinkedHashMap<>();
    interface Check { void run() throws Exception; }
    public static void main(String[] args) throws Exception {
        String password=System.getenv("ORACLE_TEST_PASSWORD");
        if(password==null||password.isBlank()) throw new IllegalStateException("Set ORACLE_TEST_PASSWORD");
        db=new OracleDatabaseService("192.168.1.3",1521,"pdb_test",OWNER,password);
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            db.connect(); pump=new OracleDataPumpService(db,factory.getValidator());
            require("PDB_TEST".equals(value("SELECT SYS_CONTEXT('USERENV','CON_NAME') FROM DUAL")),"Wrong PDB");
            try {
                String previous = System.getenv("ZORA_RESUME_JOB");
                if (previous != null && !previous.isBlank()) {
                    require(previous.matches("ZL_STOP_[A-Z0-9]+"), "Invalid recovery job name");
                    Snapshot old = snapshot(previous);
                    System.out.println("Recovery candidate: " + old);
                    if (old.stopped() && old.master()) {
                        STOP = previous;
                        for (String name : List.of("START_JOB", "LIST_JOBS", "GET_JOB_STATUS")) {
                            results.put(name, "PREVIOUS PASS");
                        }
                        step("STOP_JOB", () -> verifyStopped(STOP));
                    }
                }
                if (!results.containsKey("STOP_JOB")) {
                    step("START_JOB", () -> start(STOP));
                    step("LIST_JOBS", () -> require(status(STOP) != null, "Job not listed"));
                    step("GET_JOB_STATUS", () -> {
                        var st = pump.getJobStatus(OWNER, STOP);
                        System.out.println(st);
                        require(st.jobName().equals(STOP) && st.ownerName().equals(OWNER)
                                && st.operation() == PumpOperation.EXPORT && st.mode() == PumpMode.SCHEMA,
                                "Wrong job identity");
                    });
                    step("STOP_JOB", () -> {
                        pump.stopJob(OWNER, STOP, true);
                        verifyStopped(STOP);
                    });
                }
                step("RESTART_JOB", () -> pump.restartJob(OWNER, STOP));
                step("COMPLETION", () -> await(() -> {
                    Snapshot st = snapshot(STOP);
                    String log = readLog(file(STOP, "log"));
                    System.out.println(st);
                    if (log.contains("completed with") || log.matches("(?s).*\\b(?:ORA|UDE)-[0-9]+.*"))
                        throw new IllegalStateException("Oracle error: " + log);
                    if (log.contains("successfully completed") && !st.master() && st.state() == null) {
                        System.out.println(log);
                        return true;
                    }
                    return false;
                }, 600));
            } catch (Exception e) { System.out.println("Stop/restart chain ended: " + e); }
            try {
                step("KILL_JOB",()->{
                    start(KILL);
                    require(snapshot(KILL).master(), "Kill candidate already disappeared");
                    pump.killJob(OWNER,KILL);
                });
                step("CLEANUP_VERIFICATION", () -> await(() -> {
                    Snapshot st = snapshot(KILL);
                    System.out.println(st);
                    require(!readLog(file(KILL,"log")).contains("successfully completed"),
                            "Job completed naturally; kill not verified");
                    return st.state() == null && !st.master();
                }, 120));
            } catch(Exception e){System.out.println("Kill chain ended: "+e);}
        } finally {
            db.disconnect();
            System.out.println("\n========== FINAL RESULTS ==========");
            for(String name:List.of("START_JOB","LIST_JOBS","GET_JOB_STATUS","STOP_JOB","RESTART_JOB","COMPLETION","KILL_JOB","CLEANUP_VERIFICATION")) System.out.println(name+": "+results.getOrDefault(name,"NOT RUN"));
            System.out.println("Passed: "+results.values().stream().filter(OracleDataPumpLifecycleDemo::passed).count()+" / 8");
            System.out.println("Job names: "+STOP+", "+KILL);
        }
        if(results.size()!=8||results.values().stream().anyMatch(v->!passed(v))) throw new IllegalStateException("Lifecycle campaign incomplete; inspect logs and jobs before retrying");
    }
    private static void start(String job) throws Exception {
        System.out.println("Job: "+job+" | Log: "+file(job,"log"));
        var r=pump.startExport(new DataPumpExportRequest(job,PumpMode.SCHEMA,"DATA_PUMP_DIR",file(job,"dmp"),file(job,"log"),List.of(OWNER),List.of(),List.of(),1,PumpContent.ALL,PumpCompression.NONE,false));
        require(r.jobName().equals(job)&&r.ownerName().equals(OWNER),"Wrong job reference");
    }
    private static String file(String job,String ext){return job.toLowerCase(Locale.ROOT)+"."+ext;}
    private static DataPumpJobStatus status(String job) throws SQLException {
        return pump.listJobs().stream().filter(s->s.ownerName().equals(OWNER)&&s.jobName().equals(job)).findFirst().orElse(null);
    }
    private static boolean passed(String result) {
        return "PASS".equals(result) || "PREVIOUS PASS".equals(result);
    }
    private record Snapshot(String job, String state, String operation, boolean master) {
        boolean stopped() {
            return "NOT RUNNING".equalsIgnoreCase(state) || "STOPPED".equalsIgnoreCase(state);
        }
    }
    private static Snapshot snapshot(String job) throws SQLException {
        return db.withConnection(c -> {
            String state = null, operation = null;
            boolean master;
            try (var s = c.prepareStatement("SELECT STATE, OPERATION FROM DBA_DATAPUMP_JOBS WHERE OWNER_NAME=? AND JOB_NAME=?")) {
                s.setString(1, OWNER); s.setString(2, job);
                try (var r = s.executeQuery()) {
                    if (r.next()) { state = r.getString(1); operation = r.getString(2); }
                }
            }
            try (var s = c.prepareStatement("SELECT COUNT(*) FROM USER_TABLES WHERE TABLE_NAME=?")) {
                s.setString(1, job);
                try (var r = s.executeQuery()) { r.next(); master = r.getInt(1) > 0; }
            }
            return new Snapshot(job, state == null ? null : state.trim(), operation, master);
        });
    }
    private static void verifyStopped(String job) throws Exception {
        await(() -> {
            Snapshot st = snapshot(job);
            System.out.println(st);
            String log = readLog(file(job,"log"));
            require(!log.contains("successfully completed"), "Export finished before STOP could take effect");
            if (st.state() == null && !st.master()) {
                throw new IllegalStateException("Job and master table disappeared. Log: " + log);
            }
            return st.stopped() && st.master();
        }, 30);
    }
    private static String value(String sql) throws SQLException {
        return db.withConnection(c->{try(var s=c.createStatement();var r=s.executeQuery(sql)){if(!r.next())throw new SQLException("No result");return r.getString(1);}});
    }
    private static String readLog(String log) throws SQLException {
        return db.withConnection(c->{try(var s=c.prepareCall("""
            DECLARE
              f UTL_FILE.FILE_TYPE; l VARCHAR2(32767); r VARCHAR2(32767):='';
            BEGIN
              BEGIN f:=UTL_FILE.FOPEN('DATA_PUMP_DIR',?, 'R',32767);
              EXCEPTION WHEN UTL_FILE.INVALID_PATH OR UTL_FILE.INVALID_OPERATION THEN NULL; END;
              IF UTL_FILE.IS_OPEN(f) THEN
                LOOP
                  BEGIN UTL_FILE.GET_LINE(f,l); EXCEPTION WHEN NO_DATA_FOUND THEN EXIT; END;
                  IF REGEXP_LIKE(l,'ORA-[0-9]+|UDE-[0-9]+') OR l LIKE 'Job %completed%' THEN
                    r:=SUBSTR(r||l||CHR(10),1,30000);
                  END IF;
                END LOOP;
                UTL_FILE.FCLOSE(f);
              END IF;
              ?:=r;
            END;
            """)){s.setString(1,log);s.registerOutParameter(2,Types.VARCHAR);s.execute();return Objects.toString(s.getString(2),"");}});
    }
    interface Condition { boolean ok() throws Exception; }
    private static void await(Condition c,int seconds) throws Exception {
        long end=System.nanoTime()+seconds*1_000_000_000L;
        do {if(c.ok())return;Thread.sleep(1000);}while(System.nanoTime()<end);
        throw new IllegalStateException("Timeout after "+seconds+" seconds");
    }
    private static void step(String name,Check c) throws Exception {
        System.out.println("\n========== "+name+" ==========");
        try{c.run();results.put(name,"PASS");System.out.println("PASS");}
        catch(Exception e){results.put(name,"FAIL: "+e.getMessage());e.printStackTrace(System.out);throw e;}
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
