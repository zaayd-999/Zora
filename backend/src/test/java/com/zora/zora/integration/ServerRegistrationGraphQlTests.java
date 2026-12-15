package com.zora.zora.integration;

import com.jayway.jsonpath.JsonPath;
import com.zora.zora.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class ServerRegistrationGraphQlTests extends AuthIntegrationTestSupport {
    @Test
    void serverRegistrationUsesTheSignedInOwner() throws Exception {
        String query = "{ servers { id name } }";
        assertUnauthenticated(graphQl(query, null, null));
        String login = login(PostgresTestDatabase.SEED_USERNAME, PostgresTestDatabase.SEED_PASSWORD);
        assertNoErrors(login);
        String token = JsonPath.read(login, "$.data.login.data.accessToken");
        String added = graphQl("""
                mutation { addServer(input: {name: "dev", host: "localhost"}) { id } }
                """, null, token);
        assertNoErrors(added);
        String id = JsonPath.read(added, "$.data.addServer.id");
        String listed = graphQl(query, null, token);
        assertNoErrors(listed);
        assertEquals(id, JsonPath.read(listed, "$.data.servers[0].id"));
        String removed = graphQl("mutation($id: ID!) { removeServer(id: $id) }", Map.of("id", id), token);
        assertNoErrors(removed);
        assertEquals(Boolean.TRUE, JsonPath.read(removed, "$.data.removeServer"));
    }
}
