package com.zora.zora.database.oracle.datapump;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;
import jakarta.validation.Validation;
import java.sql.*;
import java.util.*;

public class OracleDataPumpBatchDemo {
    private static final String SOURCE = "ZORA_TEST";
    private static final String ACTION = "ZORA_BATCH_ACTION";
    private static final String FULL = "zora_comp_meta_01.dmp";
    private static final String RUN = Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT);
    private static OracleDatabaseService db;
    private static OracleDataPumpService pump;
    private static final Map<String,String> results = new LinkedHashMap<>();
    @FunctionalInterface interface Test { void run() throws Exception; }

    public static void main(String[] args) throws Exception {
        String password = System.getenv("ORACLE_TEST_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("Set ORACLE_TEST_PASSWORD");
        db = new OracleDatabaseService("192.168.1.3",1521,"pdb_test",SOURCE,password);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            db.connect();
            pump = new OracleDataPumpService(db,factory.getValidator());
            require("PDB_TEST".equals(value("SELECT SYS_CONTEXT('USERENV','CON_NAME') FROM DUAL")),"Wrong PDB");
            run("SETUP",ACTION,List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.SKIP,PumpContent.ALL,1,List.of(),List.of());
            require(count(ACTION,"CUSTOMERS") == 10000,"Action fixture must contain 10000 customers");
            require(equal(ACTION,"CUSTOMERS","CUSTOMERS"),"Action fixture differs from source");
            test("SKIP", () -> {
                sql("UPDATE "+ACTION+".CUSTOMERS SET NAME='BATCH_SENTINEL' WHERE CUSTOMER_ID=1");
                try {
                    run("SKIP", ACTION, List.of(FULL), List.of("CUSTOMERS"), TableExistsAction.SKIP, PumpContent.ALL,1,List.of(),List.of());
                    require(count(ACTION,"CUSTOMERS")==10000,"Row count changed");
                    require("BATCH_SENTINEL".equals(value("SELECT NAME FROM "+ACTION+".CUSTOMERS WHERE CUSTOMER_ID=1")),"Existing row overwritten");
                } finally {
                    sql("UPDATE "+ACTION+".CUSTOMERS T SET NAME=(SELECT S.NAME FROM ZORA_TEST.CUSTOMERS S WHERE S.CUSTOMER_ID=T.CUSTOMER_ID) WHERE CUSTOMER_ID=1");
                }
            });
            test("APPEND", () -> {
                sql("DELETE FROM "+ACTION+".CUSTOMERS");
                sql("INSERT INTO "+ACTION+".CUSTOMERS (CUSTOMER_ID,NAME,EMAIL) VALUES (-1,'BATCH_SENTINEL','batch-sentinel@example.com')");
                run("APPEND",ACTION,List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.APPEND,PumpContent.DATA_ONLY,1,List.of(),List.of());
                require(count(ACTION,"CUSTOMERS")==10001,"Expected 10001 rows");
                require(number("SELECT COUNT(*) FROM "+ACTION+".CUSTOMERS WHERE CUSTOMER_ID=-1")==1,"Sentinel missing");
                sql("DELETE FROM "+ACTION+".CUSTOMERS WHERE CUSTOMER_ID=-1");
                require(equal(ACTION,"CUSTOMERS","CUSTOMERS"),"Data mismatch");
            });
            test("TRUNCATE", () -> {
                sql("DELETE FROM "+ACTION+".CUSTOMERS");
                sql("INSERT INTO "+ACTION+".CUSTOMERS (CUSTOMER_ID,NAME,EMAIL) VALUES (-1,'BATCH_SENTINEL','batch-sentinel@example.com')");
                run("TRUNC",ACTION,List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.TRUNCATE,PumpContent.DATA_ONLY,1,List.of(),List.of());
                require(equal(ACTION,"CUSTOMERS","CUSTOMERS"),"TRUNCATE did not restore exact data");
            });
            test("REPLACE", () -> {
                sql("ALTER TABLE "+ACTION+".CUSTOMERS ADD (BATCH_MARKER NUMBER)");
                run("REPLACE",ACTION,List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.REPLACE,PumpContent.ALL,1,List.of(),List.of());
                require(number("SELECT COUNT(*) FROM ALL_TAB_COLUMNS WHERE OWNER='"+ACTION+"' AND TABLE_NAME='CUSTOMERS' AND COLUMN_NAME='BATCH_MARKER'")==0,"Extra column survived");
                require(equal(ACTION,"CUSTOMERS","CUSTOMERS"),"Data mismatch");
            });
            test("REMAP_TABLESPACE", () -> {
                run("TS","ZORA_BATCH_TS",List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.SKIP,PumpContent.ALL,1,List.of(new TablespaceRemap("USERS","ZORA_DATA")),List.of());
                require("ZORA_DATA".equals(value("SELECT TABLESPACE_NAME FROM ALL_TABLES WHERE OWNER='ZORA_BATCH_TS' AND TABLE_NAME='CUSTOMERS'")),"Wrong tablespace");
                require(equal("ZORA_BATCH_TS","CUSTOMERS","CUSTOMERS"),"Data mismatch");
            });
            test("REMAP_TABLE", () -> {
                run("RENAME","ZORA_BATCH_RENAME",List.of(FULL),List.of("CUSTOMERS"),TableExistsAction.SKIP,PumpContent.ALL,1,List.of(),List.of(new TableRemap(SOURCE,"CUSTOMERS","CUSTOMERS_COPY")));
                require(equal("ZORA_BATCH_RENAME","CUSTOMERS_COPY","CUSTOMERS"),"Renamed table data mismatch");
                require(number("SELECT COUNT(*) FROM ALL_TABLES WHERE OWNER='ZORA_BATCH_RENAME' AND TABLE_NAME='CUSTOMERS'")==0,"Original table name exists");
            });
            List<String> files = List.of("zora_parallel_export_01_01.dmp","zora_parallel_export_01_02.dmp","zora_parallel_export_01_03.dmp","zora_parallel_export_01_04.dmp");
            test("PARALLEL", () -> {
                run("PAR","ZORA_BATCH_PAR",files,List.of(),TableExistsAction.SKIP,PumpContent.ALL,4,List.of(),List.of());
                verifySchema("ZORA_BATCH_PAR");
            });
            test("MULTIPLE_DUMP_FILES", () -> {
                run("MULTI","ZORA_BATCH_MULTI",files,List.of(),TableExistsAction.SKIP,PumpContent.ALL,1,List.of(),List.of());
                verifySchema("ZORA_BATCH_MULTI");
            });
        } finally {
            db.disconnect();
            System.out.println("\n========== FINAL RESULTS ==========");
            results.forEach((k,v)->System.out.println(k+": "+v));
            System.out.println("Passed: "+results.values().stream().filter("PASS"::equals).count()+" / 8");
        }
        if (results.size()!=8 || results.values().stream().anyMatch(v->!v.equals("PASS"))) throw new IllegalStateException("Campaign incomplete or failed; inspect logs");
    }
    private static void test(String name, Test test) {
        System.out.println("\n========== "+name+" ==========");
        try { test.run(); results.put(name,"PASS"); }
        catch(Exception e) { results.put(name,"FAIL: "+e.getMessage()); e.printStackTrace(System.out); if (e.getMessage()!=null && e.getMessage().startsWith("Timeout")) throw new IllegalStateException("Stopping campaign because a job may still be running",e); }
    }
    private static void run(String tag,String target,List<String> files,List<String> tables,TableExistsAction action,PumpContent content,int parallel,List<TablespaceRemap> ts,List<TableRemap> rename) throws Exception {
        String job="ZB_"+tag+"_"+RUN, log=job.toLowerCase(Locale.ROOT)+".log";
        boolean schema=tables.isEmpty();
        var request=new DataPumpImportRequest(job,schema?PumpMode.SCHEMA:PumpMode.TABLE,"DATA_PUMP_DIR",files,log,schema?List.of(SOURCE):List.of(),tables.stream().map(t->SOURCE+"."+t).toList(),List.of(),parallel,content,action,List.of(new SchemaRemap(SOURCE,target)),ts,rename);
        System.out.println("Job: "+job+" | Log: "+log);
        var ref=pump.startImport(request,action==TableExistsAction.TRUNCATE||action==TableExistsAction.REPLACE);
        for(int i=0;i<600;i++) {
            var status=pump.listJobs().stream().filter(j->j.jobName().equals(ref.jobName())&&j.ownerName().equals(ref.ownerName())).findFirst().orElse(null);
            if(status!=null) System.out.println("State="+status.state()+" Degree="+status.degree());
            String report=readLog(log);
            if(report.contains("FINAL:")) {
                System.out.println(report);
                require(!report.contains("UNEXPECTED:") && (action==TableExistsAction.SKIP || !report.contains("ORA-39151")),"Unexpected Oracle errors in "+log);
                require(report.contains("successfully completed")||report.contains("completed with"),"Job did not complete normally");
                if(report.contains("completed with")) require(report.contains("EXPECTED:"),"Job completed with unclassified errors");
                return;
            }
            if(status!=null && (status.state()==PumpJobState.STOPPED||status.state()==PumpJobState.NOT_RUNNING)) throw new IllegalStateException("Job inactive: "+job);
            Thread.sleep(1000);
        }
        throw new IllegalStateException("Timeout; job may still be running: "+job);
    }
    private static String readLog(String log) throws SQLException {
        return db.withConnection(c->{
            try(CallableStatement s=c.prepareCall("""
                DECLARE
                  f UTL_FILE.FILE_TYPE; l VARCHAR2(32767); r VARCHAR2(32767):='';
                BEGIN
                  BEGIN
                    f:=UTL_FILE.FOPEN('DATA_PUMP_DIR',?, 'R',32767);
                  EXCEPTION WHEN UTL_FILE.INVALID_PATH OR UTL_FILE.INVALID_OPERATION THEN NULL; END;
                  IF UTL_FILE.IS_OPEN(f) THEN
                  LOOP
                    BEGIN UTL_FILE.GET_LINE(f,l); EXCEPTION WHEN NO_DATA_FOUND THEN EXIT; END;
                    IF REGEXP_LIKE(l,'ORA-[0-9]+|UDE-[0-9]+') THEN
                      IF INSTR(l,'ORA-39151')>0 OR (INSTR(l,'ORA-31684')>0 AND INSTR(l,'USER')>0) THEN
                        r:=r||'EXPECTED: '||l||CHR(10);
                      ELSE r:=r||'UNEXPECTED: '||l||CHR(10); END IF;
                    END IF;
                    IF l LIKE 'Job %successfully completed%' OR l LIKE 'Job %completed with%' OR l LIKE 'Job %stopped%' THEN r:=r||'FINAL: '||l||CHR(10); END IF;
                  END LOOP;
                  UTL_FILE.FCLOSE(f);
                  END IF;
                  ?:=r;
                END;
                """)) {
                s.setString(1,log); s.registerOutParameter(2,Types.VARCHAR); s.execute();
                return Objects.toString(s.getString(2),"");
            }
        });
    }
    private static void verifySchema(String owner) throws SQLException {
        for(String t:List.of("CUSTOMERS","PRODUCTS","ORDERS","ORDER_ITEMS","DEPARTMENTS","EMPLOYEES")) require(equal(owner,t,t),"Data mismatch: "+t);
        require(number("SELECT COUNT(*) FROM ALL_OBJECTS WHERE OWNER='"+owner+"' AND STATUS<>'VALID'")==0,"Invalid objects");
    }
    private static boolean equal(String owner,String target,String source) throws SQLException {
        String a=SOURCE+"."+source,b=owner+"."+target;
        return count(owner,target)==count(SOURCE,source)&&number("SELECT COUNT(*) FROM (SELECT * FROM "+a+" MINUS SELECT * FROM "+b+")")==0&&number("SELECT COUNT(*) FROM (SELECT * FROM "+b+" MINUS SELECT * FROM "+a+")")==0;
    }
    private static long count(String owner,String table) throws SQLException {return number("SELECT COUNT(*) FROM "+owner+"."+table);}
    private static long number(String query) throws SQLException {return Long.parseLong(value(query));}
    private static String value(String query) throws SQLException {return db.withConnection(c->{try(var s=c.createStatement();var r=s.executeQuery(query)){if(!r.next())throw new SQLException("No result: "+query);return r.getString(1);}});}
    private static void sql(String query) throws SQLException {db.withConnection(c->{try(var s=c.createStatement()){s.executeUpdate(query);if(!c.getAutoCommit())c.commit();return null;}});}
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
}
