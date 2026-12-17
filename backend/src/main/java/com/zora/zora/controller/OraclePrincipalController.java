package com.zora.zora.controller;

import com.zora.zora.model.OraclePrincipal;
import com.zora.zora.service.OraclePrincipalService;
import graphql.GraphQLContext;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.sql.SQLException;
import java.util.List;

@Controller
public class OraclePrincipalController {
    private final OraclePrincipalService service;

    public OraclePrincipalController(OraclePrincipalService service) { this.service = service; }

    @QueryMapping
    public List<OraclePrincipal> oraclePrincipals(@Argument String serverId, @Argument String container, GraphQLContext context) throws SQLException {
        return service.list(RegistrationOwner.from(context), serverId, container);
    }

    @MutationMapping
    public boolean editOraclePrincipal(@Argument String serverId, @Argument String container, @Argument OraclePrincipal.Kind kind,
            @Argument String name, @Argument OraclePrincipal.Action action, @Argument String value,
            @Argument String adminPassword, GraphQLContext context) throws SQLException {
        return service.edit(RegistrationOwner.from(context), serverId, container, kind, name, action, value, adminPassword);
    }
}
