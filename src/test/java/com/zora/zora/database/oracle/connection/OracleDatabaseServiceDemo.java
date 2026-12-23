package com.zora.zora.database.oracle.connection;

import com.zora.zora.database.common.query.dto.QueryResult;
import com.zora.zora.database.common.query.dto.QueryResults;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class OracleDatabaseServiceDemo {

    public static void main(String[] args) throws SQLException {

        OracleDatabaseService service =
                new OracleDatabaseService(
                        "192.168.1.3",
                        1521,
                        "pdb_test",
                        "ZORA_TEST",
                        System.getenv("ORACLE_TEST_PASSWORD")
                );

        try {

            // 1. Connection
            section("CONNECTION");

            service.connect();

            System.out.println("Connected successfully!");

            // 2. Database information
            section("DATABASE INFORMATION");

            service.withConnection(connection -> {

                var metadata = connection.getMetaData();

                System.out.println("Database : "
                        + metadata.getDatabaseProductName());

                System.out.println("Version  : "
                        + metadata.getDatabaseProductVersion());

                System.out.println("Username : "
                        + metadata.getUserName());

                System.out.println("URL      : "
                        + metadata.getURL());

                System.out.println("AutoCommit: "
                        + connection.getAutoCommit());

                return null;
            });

            // 3. Query without parameters
            section("QUERY WITHOUT PARAMETERS");

            QueryResults customers = service.query("""
                    SELECT customer_id, name, email
                    FROM customers
                    ORDER BY customer_id
                    FETCH FIRST 10 ROWS ONLY
                    """);

            printTable(customers);

            // 4. Query with varargs
            section("QUERY WITH VARARGS");

            QueryResults filteredCustomers = service.query("""
                    SELECT customer_id, name, email
                    FROM customers
                    WHERE customer_id BETWEEN ? AND ?
                    ORDER BY customer_id
                    """, 5, 10);

            printTable(filteredCustomers);

            // 5. Query with List<Object>
            section("QUERY WITH LIST PARAMETERS");

            QueryResults products = service.query("""
                    SELECT product_id, name, price, stock
                    FROM products
                    WHERE price BETWEEN ? AND ?
                    ORDER BY price
                    FETCH FIRST 10 ROWS ONLY
                    """, List.<Object>of(100, 500));

            printTable(products);

            // 6. FetchOne with varargs
            section("FETCH ONE WITH VARARGS");

            QueryResult customer = service.fetchOne("""
                    SELECT customer_id, name, email
                    FROM customers
                    WHERE customer_id = ?
                    """, 5);

            printRow(customer);

            // 7. FetchOne with List<Object>
            section("FETCH ONE WITH LIST PARAMETERS");

            QueryResult product = service.fetchOne("""
                    SELECT product_id, name, price, stock
                    FROM products
                    WHERE product_id = ?
                    """, List.<Object>of(10));

            printRow(product);

            // 8. FetchOne without results
            section("FETCH NONEXISTENT CUSTOMER");

            QueryResult missing = service.fetchOne("""
                    SELECT *
                    FROM customers
                    WHERE customer_id = ?
                    """, -1);

            System.out.println("Result: " + missing);

            // 9. Database statistics
            section("DATASET STATISTICS");

            printTable(service.query("""
                    SELECT 'CUSTOMERS' AS table_name,
                           COUNT(*) AS total
                    FROM customers

                    UNION ALL

                    SELECT 'PRODUCTS', COUNT(*)
                    FROM products

                    UNION ALL

                    SELECT 'ORDERS', COUNT(*)
                    FROM orders

                    UNION ALL

                    SELECT 'ORDER_ITEMS', COUNT(*)
                    FROM order_items
                    """));

            // 10. Execute INSERT, UPDATE and DELETE
            testExecute(service);

            // 11. Session consistency
            section("ORACLE SESSION CONSISTENCY");

            String session1 = getSessionId(service);
            String session2 = getSessionId(service);

            System.out.println("Session 1: " + session1);
            System.out.println("Session 2: " + session2);

            System.out.println("Same session: "
                    + session1.equals(session2));

            // 12. Exception handling
            section("EXCEPTION HANDLING");

            try {

                service.query("""
                        SELECT *
                        FROM ZORA_NONEXISTENT_TABLE
                        """);

                System.out.println("Unexpected success!");

            } catch (RuntimeException e) {

                System.out.println("Exception caught successfully.");
                System.out.println("Message: " + e.getMessage());
            }

            // 13. Disconnect
            section("DISCONNECTION");

            service.disconnect();

            System.out.println("Disconnected successfully!");

            // 14. Automatic reconnection
            section("AUTOMATIC RECONNECTION");

            QueryResult result = service.fetchOne("""
                    SELECT USER AS username
                    FROM dual
                    """);

            printRow(result);

            System.out.println("Previous session: " + session1);
            System.out.println("Current session : "
                    + getSessionId(service));

            section("DEMONSTRATION COMPLETED");

        } finally {

            service.disconnect();

            System.out.println("Connection closed.");
        }
    }

    private static void testExecute(
            OracleDatabaseService service) {

        section("EXECUTE - CREATE TABLE");

        String table = "ZORA_DEMO_"
                + Long.toHexString(System.nanoTime()).toUpperCase();

        boolean created = false;

        try {

            service.execute("""
                    CREATE TABLE %s (
                        id NUMBER PRIMARY KEY,
                        name VARCHAR2(100) NOT NULL,
                        balance NUMBER(10,2)
                    )
                    """.formatted(table));

            created = true;

            System.out.println("Created table: " + table);

            // INSERT
            section("EXECUTE - INSERT");

            int inserted = service.execute("""
                    INSERT INTO %s (id, name, balance)
                    VALUES (?, ?, ?)
                    """.formatted(table),
                    1, "Test Customer", 1500);

            System.out.println("Inserted rows: " + inserted);

            printTable(service.query(
                    "SELECT * FROM " + table));

            // UPDATE
            section("EXECUTE - UPDATE");

            int updated = service.execute("""
                    UPDATE %s
                    SET balance = ?
                    WHERE id = ?
                    """.formatted(table),
                    List.<Object>of(2500, 1));

            System.out.println("Updated rows: " + updated);

            printTable(service.query(
                    "SELECT * FROM " + table));

            // DELETE
            section("EXECUTE - DELETE");

            int deleted = service.execute("""
                    DELETE FROM %s
                    WHERE id = ?
                    """.formatted(table), 1);

            System.out.println("Deleted rows: " + deleted);

            printTable(service.query(
                    "SELECT * FROM " + table));

        } finally {

            if (created) {

                section("EXECUTE - CLEANUP");

                service.execute("DROP TABLE " + table + " PURGE");

                System.out.println("Demo table removed.");
            }
        }
    }

    private static String getSessionId(
            OracleDatabaseService service) throws SQLException {

        return service.withConnection(connection -> {

            try (var statement = connection.prepareStatement("""
                    SELECT SYS_CONTEXT('USERENV', 'SID')
                           || ':' ||
                           SYS_CONTEXT('USERENV', 'SESSIONID')
                    FROM dual
                    """);

                 var result = statement.executeQuery()) {

                result.next();

                return result.getString(1);
            }
        });
    }

    private static void section(String title) {

        System.out.println();
        System.out.println("=".repeat(65));
        System.out.println(title);
        System.out.println("=".repeat(65));
    }

    private static void printRow(QueryResult row) {

        if (row == null) {

            System.out.println("No result.");
            return;
        }

        row.forEach((key, value) ->
                System.out.printf("%-20s : %s%n", key, value));
    }

    private static void printTable(QueryResults rows) {

        if (rows == null || rows.isEmpty()) {

            System.out.println("No rows returned.");
            return;
        }

        List<String> columns =
                new ArrayList<>(rows.get(0).keySet());

        int[] widths = new int[columns.size()];

        for (int i = 0; i < columns.size(); i++) {

            String column = columns.get(i);

            widths[i] = column.length();

            for (QueryResult row : rows) {

                String value = String.valueOf(row.get(column));

                widths[i] = Math.max(
                        widths[i], value.length());
            }
        }

        printSeparator(widths);

        for (int i = 0; i < columns.size(); i++) {

            System.out.printf(
                    "| %-" + widths[i] + "s ",
                    columns.get(i));
        }

        System.out.println("|");

        printSeparator(widths);

        for (QueryResult row : rows) {

            for (int i = 0; i < columns.size(); i++) {

                System.out.printf(
                        "| %-" + widths[i] + "s ",
                        String.valueOf(row.get(columns.get(i))));
            }

            System.out.println("|");
        }

        printSeparator(widths);

        System.out.println("Rows returned: " + rows.size());
    }

    private static void printSeparator(int[] widths) {

        for (int width : widths) {

            System.out.print("+");
            System.out.print("-".repeat(width + 2));
        }

        System.out.println("+");
    }
}