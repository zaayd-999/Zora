package com.zora.zora.controller;

import com.zora.zora.service.OracleConnectionManager;
import graphql.GraphQLContext;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import java.sql.SQLException;

@Controller
public class OracleContainerController {
    private final OracleConnectionManager connections;
    public OracleContainerController(OracleConnectionManager connections) { this.connections = connections; }

    @QueryMapping
    public OracleConnectionManager.ContainerCatalog oracleContainers(@Argument String serverId, GraphQLContext context) throws SQLException {
        return connections.containers(RegistrationOwner.from(context), serverId);
    }
}
