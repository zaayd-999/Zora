package com.zora.zora;

import graphql.schema.GraphQLSchema;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class AuthGraphQlSchemaTests {
    @Test
    void mergedSchemaContainsFriendAuthAndPreservedSignupOperations() throws Exception {
        SchemaParser parser = new SchemaParser();
        TypeDefinitionRegistry registry = parser.parse(read("graphql/schema.graphqls"));
        registry.merge(parser.parse(read("graphql/auth.graphqls")));
        GraphQLSchema schema = new SchemaGenerator().makeExecutableSchema(
                registry, RuntimeWiring.newRuntimeWiring().build());

        for (String field : new String[] {"login", "register", "refreshToken", "logout",
                "sendRegistrationCode", "verifyRegistrationCode", "passwordRecovery",
                "verifyResetCode", "resetPassword", "changePassword"}) {
            assertNotNull(schema.getMutationType().getFieldDefinition(field), field);
        }
        assertNotNull(schema.getQueryType().getFieldDefinition("me"));
        assertNotNull(schema.getType("ApiResponseAuth"));
    }

    private String read(String resource) throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
