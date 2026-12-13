package com.zora.zora.database.common.connection;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface ConnectionCallback<T> {
    T execute(Connection connection) throws SQLException;
}
