package com.zora.zora.repository;

import com.zora.zora.dto.ServerInput;
import com.zora.zora.dto.SshInput;
import com.zora.zora.model.Server;
import com.zora.zora.service.ServerCredentialCipher;
import com.zora.zora.service.OracleConnectionManager.RegisteredConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Repository
public class ServerRegistrationRepository {
    private static final String FIELDS = "id, name, host, port, service_name, oracle_username, ssh_host";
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

    @Transactional
    public Server add(UUID owner, ServerInput input) {
        UUID id = UUID.randomUUID();
        Server server = metadata(id, input);
        if (input.ssh() != null) validateSsh(input.ssh());
        jdbc.update("""
                INSERT INTO servers_oracle (id, user_id, name, host, port, service_name, oracle_username, password_encrypted)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, owner, server.name(), server.host(), server.port(), server.serviceName(), server.username(),
                credentials.encrypt(id, input.password()));
        if (input.ssh() != null) configureSsh(owner, id, input.ssh());
        return get(owner, id);
    }

    @Transactional
    public Server update(UUID owner, UUID id, ServerInput input) {
        Server server = metadata(id, input);
        if (input.ssh() != null) validateSsh(input.ssh());
        int changed = jdbc.update("""
                UPDATE servers_oracle SET name = ?, host = ?, port = ?, service_name = ?, oracle_username = ?,
                    password_encrypted = COALESCE(?, password_encrypted), updated_at = now()
                WHERE id = ? AND user_id = ?
                """, server.name(), server.host(), server.port(), server.serviceName(), server.username(),
                credentials.encrypt(id, input.password()), id, owner);
        if (changed == 0) throw new IllegalArgumentException("Server not found");
        if (input.ssh() != null) configureSsh(owner, id, input.ssh());
        return get(owner, id);
    }

    public Server configureSsh(UUID owner, UUID id, SshInput input) {
        validateSsh(input);
        int port = input.port() == null ? 22 : input.port();
        int changed = jdbc.update("""
                UPDATE servers_oracle SET ssh_host = ?, ssh_port = ?, ssh_username = ?,
                    ssh_host_fingerprint = ?, ssh_private_key_encrypted = ?, updated_at = now()
                WHERE id = ? AND user_id = ?
                """, input.host().trim(), port, input.username().trim(), input.hostFingerprint().trim(),
                credentials.encrypt(id, input.privateKey()), id, owner);
        if (changed == 0) throw new IllegalArgumentException("Server not found");
        return get(owner, id);
    }

    public Server removeSsh(UUID owner, UUID id) {
        int changed = jdbc.update("""
                UPDATE servers_oracle SET ssh_host = NULL, ssh_port = NULL, ssh_username = NULL,
                    ssh_host_fingerprint = NULL, ssh_private_key_encrypted = NULL, updated_at = now()
                WHERE id = ? AND user_id = ?
                """, id, owner);
        if (changed == 0) throw new IllegalArgumentException("Server not found");
        return get(owner, id);
    }

    public SshConnection resolveSsh(UUID owner, UUID id) {
        return jdbc.query("""
                SELECT ssh_host, ssh_port, ssh_username, ssh_host_fingerprint, ssh_private_key_encrypted
                FROM servers_oracle WHERE id = ? AND user_id = ? AND ssh_host IS NOT NULL
                """, (row, index) -> new SshConnection(row.getString("ssh_host"), row.getInt("ssh_port"),
                row.getString("ssh_username"), row.getString("ssh_host_fingerprint"),
                credentials.decrypt(id, row.getString("ssh_private_key_encrypted"))), id, owner)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("SSH is not configured for this server"));
    }

    public record SshConnection(String host, int port, String username, String hostFingerprint, String privateKey) {}

    private Server get(UUID owner, UUID id) {
        return jdbc.query("SELECT " + FIELDS + " FROM servers_oracle WHERE id = ? AND user_id = ?",
                (row, index) -> server(row), id, owner).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Server not found"));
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

    private static void validateSsh(SshInput input) {
        if (input == null || input.host() == null || input.host().isBlank() || input.host().length() > 255)
            throw new IllegalArgumentException("SSH host is required (up to 255 characters)");
        if (input.port() != null && (input.port() < 1 || input.port() > 65535))
            throw new IllegalArgumentException("SSH port must be between 1 and 65535");
        if (input.username() == null || input.username().isBlank() || input.username().length() > 255)
            throw new IllegalArgumentException("SSH username is required (up to 255 characters)");
        if (input.hostFingerprint() == null || !input.hostFingerprint().trim().matches("SHA256:[A-Za-z0-9+/]{43}=?"))
            throw new IllegalArgumentException("Enter a SHA256 SSH host fingerprint");
        if (input.privateKey() == null || !input.privateKey().contains("-----BEGIN ")
                || input.privateKey().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 16 * 1024)
            throw new IllegalArgumentException("Enter an unencrypted PEM/OpenSSH private key (up to 16 KiB)");
    }

    private static Server server(ResultSet row) throws SQLException {
        return new Server(row.getString("id"), row.getString("name"), row.getString("host"), row.getInt("port"),
                row.getString("service_name"), row.getString("oracle_username"), row.getString("ssh_host") != null);
    }
}
