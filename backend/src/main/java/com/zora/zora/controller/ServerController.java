package com.zora.zora.controller;

import com.zora.zora.dto.ServerInput;
import com.zora.zora.dto.SshInput;
import com.zora.zora.dto.SshConnectionTest;
import com.zora.zora.dto.TableColumnInput;
import com.zora.zora.model.DashboardOverview;
import com.zora.zora.model.SchemaTable;
import com.zora.zora.model.Server;
import com.zora.zora.model.ServerStatus;
import com.zora.zora.model.TableCreationResult;
import com.zora.zora.model.UserCreationResult;
import com.zora.zora.service.ConnectivityService;
import com.zora.zora.repository.ServerRegistrationRepository;
import graphql.GraphQLContext;
import com.zora.zora.service.OracleDashboardService;
import com.zora.zora.service.OracleUserService;
import com.zora.zora.ssh.SSHService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.sql.SQLException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Controller
public class ServerController {

    private final ConnectivityService connectivityService;
    private final OracleDashboardService dashboardService;
    private final ServerRegistrationRepository registrations;
    private final OracleUserService userService;

    public ServerController(
            ConnectivityService connectivityService,
            OracleDashboardService dashboardService,
            ServerRegistrationRepository registrations,
            OracleUserService userService
    ) {
        this.connectivityService = connectivityService;
        this.dashboardService = dashboardService;
        this.registrations = registrations;
        this.userService = userService;
    }

    @QueryMapping
    public List<Server> servers(GraphQLContext context) {
        return registrations.list(RegistrationOwner.from(context));
    }

    @QueryMapping
    public DashboardOverview dashboard(@Argument String serverId, @Argument String container, @Argument String range, GraphQLContext context) throws SQLException {
        return dashboardService.getDashboard(RegistrationOwner.from(context), serverId, container, range == null ? "1h" : range);
    }

    @QueryMapping
    public List<SchemaTable> tables(@Argument String serverId, @Argument String container, GraphQLContext context) throws SQLException {
        return dashboardService.listTables(RegistrationOwner.from(context), serverId, container);
    }

    @MutationMapping
    public Server addServer(@Argument ServerInput input, GraphQLContext context) {
        return registrations.add(RegistrationOwner.from(context), input);
    }

    @MutationMapping
    public boolean removeServer(@Argument String id, GraphQLContext context) {
        return registrations.remove(RegistrationOwner.from(context), UUID.fromString(id));
    }

    @MutationMapping
    public Server updateServer(@Argument String id, @Argument ServerInput input, GraphQLContext context) {
        return registrations.update(RegistrationOwner.from(context), UUID.fromString(id), input);
    }

    @MutationMapping
    public Server configureServerSsh(@Argument String id, @Argument SshInput input, GraphQLContext context) {
        return registrations.configureSsh(RegistrationOwner.from(context), UUID.fromString(id), input);
    }

    @MutationMapping
    public Server removeServerSsh(@Argument String id, GraphQLContext context) {
        return registrations.removeSsh(RegistrationOwner.from(context), UUID.fromString(id));
    }

    @MutationMapping
    public SshConnectionTest testServerSsh(@Argument String id, GraphQLContext context) {
        var config = registrations.resolveSsh(RegistrationOwner.from(context), UUID.fromString(id));
        try (SSHService connection = SSHService.connect(config.host(), config.port(), config.username(),
                config.privateKey(), config.hostFingerprint())) {
            return new SshConnectionTest(connection.isConnected(), "SSH authentication succeeded.");
        } catch (IOException | RuntimeException failure) {
            return new SshConnectionTest(false,
                    "SSH connection failed. Check the host, port, host fingerprint, username and private key.");
        }
    }

    @MutationMapping
    public TableCreationResult createOracleTable(
            @Argument String serverId,
            @Argument String container,
            @Argument String tableName,
            @Argument List<TableColumnInput> columns,
            @Argument String adminPassword,
            GraphQLContext context
    ) throws SQLException {
        return dashboardService.createTable(RegistrationOwner.from(context), serverId, container, tableName, columns, adminPassword);
    }

    @MutationMapping
    public UserCreationResult createOracleUser(
            @Argument String serverId,
            @Argument String container,
            @Argument String username,
            @Argument String password,
            @Argument String adminPassword,
            @Argument List<String> privileges,
            GraphQLContext context
    ) throws SQLException {
        return userService.createUser(RegistrationOwner.from(context), serverId, container, username, password, adminPassword, privileges);
    }

    @SchemaMapping(typeName = "Server")
    public ServerStatus status(Server server) {
        return connectivityService.testConnection(server.host(), server.port())
                ? ServerStatus.CONNECTED
                : ServerStatus.NOT_CONNECTED;
    }
}
