package com.zora.zora.repository;

import com.zora.zora.dto.ServerInput;
import com.zora.zora.model.Server;
import com.zora.zora.service.ServerCredentialCipher;
import com.zora.zora.service.OracleConnectionManager.RegisteredConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Repository
public class ServerRegistrationRepository {
    private static final String FIELDS = "id, name, host, port, service_name, oracle_username";
    private final JdbcTemplate jdbc;
    private final ServerCredentialCipher credentials;

    public ServerRegistrationRepository(JdbcTemplate jdbc, ServerCredentialCipher credentials) {
        this.jdbc = jdbc;
        this.credentials = credentials;
    }

    public List<Server> list(UUID owner) {
        return jdbc.query("SELECT " + FIELDS + " FROM servers_oracle WHERE user_id = ? ORDER BY created_at, id",
                (row, index) -> server(row), owner);
    }

    public Server add(UUID owner, ServerInput input) {
        UUID id = UUID.randomUUID();
        Server server = metadata(id, input);
        jdbc.update("""
                INSERT INTO servers_oracle (id, user_id, name, host, port, service_name, oracle_username, password_encrypted)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, owner, server.name(), server.host(), server.port(), server.serviceName(), server.username(),
                credentials.encrypt(id, input.password()));
        return server;
    }

    public Server update(UUID owner, UUID id, ServerInput input) {
        Server server = metadata(id, input);
        int changed = jdbc.update("""
                UPDATE servers_oracle SET name = ?, host = ?, port = ?, service_name = ?, oracle_username = ?,
                    password_encrypted = COALESCE(?, password_encrypted), updated_at = now()
                WHERE id = ? AND user_id = ?
                """, server.name(), server.host(), server.port(), server.serviceName(), server.username(),
                credentials.encrypt(id, input.password()), id, owner);
        if (changed == 0) throw new IllegalArgumentException("Server not found");
        return server;
    }

    public boolean remove(UUID owner, UUID id) {
        return jdbc.update("DELETE FROM servers_oracle WHERE user_id = ? AND id = ?", owner, id) == 1;
    }

    public RegisteredConnection resolve(UUID owner, UUID id) {
        String sql = "SELECT " + FIELDS + ", password_encrypted FROM servers_oracle WHERE user_id = ?";
        String filter = id == null ? " ORDER BY created_at, id LIMIT 1" : " AND id = ?";
        Object[] parameters = id == null ? new Object[]{owner} : new Object[]{owner, id};
        return jdbc.query(sql + filter, (row, index) -> {
            Server server = server(row);
            String password = credentials.decrypt(UUID.fromString(server.id()), row.getString("password_encrypted"));
            return new RegisteredConnection(server, server.username(), password);
        }, parameters).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Server not found"));
    }

    private static Server metadata(UUID id, ServerInput input) {
        if (input.name() == null || input.name().isBlank()) throw new IllegalArgumentException("Server name is required");
        if (input.host() == null || input.host().isBlank()) throw new IllegalArgumentException("Server host is required");
        int port = input.port() == null ? 1521 : input.port();
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Port must be between 1 and 65535");
        return new Server(id.toString(), input.name(), input.host(), port,
                input.serviceName() == null ? "" : input.serviceName(), input.username() == null ? "" : input.username());
    }

    private static Server server(ResultSet row) throws SQLException {
        return new Server(row.getString("id"), row.getString("name"), row.getString("host"), row.getInt("port"),
                row.getString("service_name"), row.getString("oracle_username"));
    }
}
