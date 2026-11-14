package com.zora.zora;

import graphql.ExecutionResult;
import graphql.GraphQL;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.execution.GraphQlSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class PdbGraphQlTests {

    @Autowired
    private GraphQlSource graphQlSource;

    @Test
    void createSqlPreviewIsAvailableThroughGraphQl() {
        GraphQL graphQl = graphQlSource.graphQl();
        ExecutionResult result = graphQl.execute("""
                query {
                    sqlPreview(action: CREATE, input: {
                        pdbName: "APP_PDB",
                        adminUser: "APP_ADMIN",
                        maxSizeBytes: 1048576,
                        openAfterCreate: true
                    }) {
                        sql
                    }
                }
                """);

        assertTrue(result.getErrors().isEmpty(), () -> result.getErrors().toString());
        @SuppressWarnings("unchecked")
        var preview = (java.util.Map<String, Object>) ((java.util.Map<String, Object>) result.getData())
                .get("sqlPreview");
        assertEquals(
                "CREATE PLUGGABLE DATABASE APP_PDB ADMIN USER APP_ADMIN IDENTIFIED BY \"<password>\" "
                        + "STORAGE (MAXSIZE 1M);\nALTER PLUGGABLE DATABASE APP_PDB OPEN READ WRITE",
                preview.get("sql")
        );
    }
}
