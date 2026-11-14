package com.zora.zora.controller;

import com.zora.zora.dto.ServerInput;
import com.zora.zora.dto.TableColumnInput;
import com.zora.zora.model.DashboardOverview;
import com.zora.zora.model.SchemaTable;
import com.zora.zora.model.Server;
import com.zora.zora.model.ServerStatus;
import com.zora.zora.model.TableCreationResult;
import com.zora.zora.model.UserCreationResult;
import com.zora.zora.service.ConnectivityService;
import com.zora.zora.service.OracleDashboardService;
import com.zora.zora.service.OraclePdbService;
import com.zora.zora.service.OracleUserService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Controller
public class ServerController {

    /**
     * In-memory store for now – replace with a repository-backed
     * implementation later.
     */
    private final List<Server> servers = new CopyOnWriteArrayList<>();
    private final ConnectivityService connectivityService;
    private final OracleDashboardService dashboardService;
    private final OraclePdbService pdbService;
    private final OracleUserService userService;

    public ServerController(
            ConnectivityService connectivityService,
            OracleDashboardService dashboardService,
            OraclePdbService pdbService,
            OracleUserService userService
    ) {
        this.connectivityService = connectivityService;
        this.dashboardService = dashboardService;
        this.pdbService = pdbService;
        this.userService = userService;
    }

    @QueryMapping
    public List<Server> servers() {
        return List.copyOf(servers);
    }

    @QueryMapping
    public DashboardOverview dashboard(@Argument String serverId, @Argument String range) throws SQLException {
        return dashboardService.getDashboard(serverId, range == null ? "1h" : range);
    }

    @QueryMapping
    public List<SchemaTable> tables(@Argument String serverId) throws SQLException {
        return dashboardService.listTables(serverId);
    }

    @MutationMapping
    public Server addServer(@Argument ServerInput input) {
        if (input.name() == null || input.name().isBlank()) {
            throw new IllegalArgumentException("Server name is required");
        }
        if (input.host() == null || input.host().isBlank()) {
            throw new IllegalArgumentException("Server host is required");
        }

        Server server = new Server(
                UUID.randomUUID().toString(),
                input.name(),
                input.host(),
                input.port(),
                input.serviceName(),
                input.username()
        );
        servers.add(server);
        dashboardService.registerConnection(server, input.username(), input.password());
        pdbService.registerConnection(server, input.username(), input.password());
        userService.registerConnection(server, input.username(), input.password());
        return server;
    }

    @MutationMapping
    public TableCreationResult createOracleTable(
            @Argument String serverId,
            @Argument String tableName,
            @Argument List<TableColumnInput> columns,
            @Argument String adminPassword
    ) throws SQLException {
        return dashboardService.createTable(serverId, tableName, columns, adminPassword);
    }

    @MutationMapping
    public UserCreationResult createOracleUser(
            @Argument String serverId,
            @Argument String username,
            @Argument String password,
            @Argument String adminPassword,
            @Argument List<String> privileges
    ) throws SQLException {
        return userService.createUser(serverId, username, password, adminPassword, privileges);
    }

    @SchemaMapping(typeName = "Server")
    public ServerStatus status(Server server) {
        return connectivityService.testConnection(server.host(), server.port())
                ? ServerStatus.CONNECTED
                : ServerStatus.NOT_CONNECTED;
    }
}
