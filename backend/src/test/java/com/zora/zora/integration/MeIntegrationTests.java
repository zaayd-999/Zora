package com.zora.zora.integration;

import com.jayway.jsonpath.JsonPath;
import com.zora.zora.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Bug 2: {@code me} must resolve the authenticated user from the GraphQL
 * context and must answer UNAUTHENTICATED for missing, expired, or wrong-kind
 * tokens instead of INTERNAL_ERROR.
 */
@EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class MeIntegrationTests extends AuthIntegrationTestSupport {

    @Test
    void meReturnsTheAuthenticatedUser() throws Exception {
        String login = login(
                PostgresTestDatabase.SEED_USERNAME,
                PostgresTestDatabase.SEED_PASSWORD
        );
        assertNoErrors(login);
        String accessToken = JsonPath.read(login, "$.data.login.accessToken");

        String response = graphQl(ME_QUERY, null, accessToken);

        assertNoErrors(response);
        assertEquals(
                PostgresTestDatabase.SEED_USERNAME,
                JsonPath.read(response, "$.data.me.username")
        );
        assertEquals(
                PostgresTestDatabase.SEED_USER_ID.toString(),
                JsonPath.read(response, "$.data.me.id")
        );
        assertEquals("admin", JsonPath.read(response, "$.data.me.role"));
    }

    @Test
    void meRejectsMissingTokenAsUnauthenticated() throws Exception {
        String response = graphQl(ME_QUERY, null, null);

        assertUnauthenticated(response);
    }

    @Test
    void meRejectsExpiredTokenAsUnauthenticated() throws Exception {
        String response = graphQl(
                ME_QUERY,
                null,
                expiredAccessToken(PostgresTestDatabase.SEED_USER_ID)
        );

        assertUnauthenticated(response);
    }

    @Test
    void meRejectsRefreshTokenUsedAsAccessToken() throws Exception {
        String login = login(
                PostgresTestDatabase.SEED_USERNAME,
                PostgresTestDatabase.SEED_PASSWORD
        );
        assertNoErrors(login);
        String refreshToken = JsonPath.read(login, "$.data.login.refreshToken");

        String response = graphQl(ME_QUERY, null, refreshToken);

        assertUnauthenticated(response);
    }
}
