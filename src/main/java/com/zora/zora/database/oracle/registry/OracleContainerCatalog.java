package com.zora.zora.database.oracle.registry;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;

public record OracleContainerCatalog(String current, List<Option> containers) {
    public record Option(String name, String openMode) {}

    static OracleContainerCatalog read(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(15);
            String current;
            try (var row = statement.executeQuery(
                    "SELECT COALESCE(SYS_CONTEXT('USERENV','CON_NAME'), SYS_CONTEXT('USERENV','DB_NAME')) FROM dual")) {
                if (!row.next() || (current = row.getString(1)) == null) {
                    throw new SQLException("Missing current Oracle container");
                }
            }

            var options = new LinkedHashMap<String, Option>();
            try (var rows = statement.executeQuery("SELECT name, open_mode FROM v$containers ORDER BY con_id")) {
                while (rows.next()) {
                    String name = rows.getString(1);
                    options.put(name, new Option(name, rows.getString(2)));
                }
            } catch (SQLException ex) {
                // Ordinary Oracle accounts may not have access to dynamic performance views.
                if (ex.getErrorCode() != 942 && ex.getErrorCode() != 1031) throw ex;
            }
            options.putIfAbsent(current, new Option(current, "CONNECTED"));
            return new OracleContainerCatalog(current, List.copyOf(options.values()));
        }
    }
}
