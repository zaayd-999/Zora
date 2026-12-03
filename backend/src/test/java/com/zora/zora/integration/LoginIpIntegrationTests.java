package com.zora.zora.integration;

import com.jayway.jsonpath.JsonPath;
import com.zora.zora.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import java.net.InetAddress;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Bug 1: login must persist the client IP without binding a String to an INET
 * column, and it must not trust an attacker-controlled X-Forwarded-For header.
 */
@EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class LoginIpIntegrationTests extends AuthIntegrationTestSupport {

    @Test
    void loginStoresIpv4Address() throws Exception {
        String response = loginWithRemoteAddress("203.0.113.7", null);

        assertNoErrors(response);
        String refreshToken = JsonPath.read(response, "$.data.login.refreshToken");
        assertEquals("203.0.113.7", storedIp(refreshToken));
    }

    @Test
    void loginStoresIpv6Address() throws Exception {
        String response = loginWithRemoteAddress("2001:db8::1", null);

        assertNoErrors(response);
        String refreshToken = JsonPath.read(response, "$.data.login.refreshToken");
        assertEquals(
                InetAddress.getByName("2001:db8::1").getHostAddress(),
                storedIp(refreshToken)
        );
    }

    @Test
    void loginStoresNullWhenRemoteAddressIsNotAnIp() throws Exception {
        // MockMvc substitutes 127.0.0.1 for an empty remote address, so an
        // unresolvable peer name is the closest HTTP-level equivalent. A truly
        // missing peer is covered by ClientIpResolverTests.
        String response = loginWithRemoteAddress("not-an-ip", null);

        assertNoErrors(response);
        String refreshToken = JsonPath.read(response, "$.data.login.refreshToken");
        assertNull(storedIp(refreshToken));
    }

    @Test
    void loginIgnoresGarbageForwardedForHeader() throws Exception {
        String response = loginWithRemoteAddress(
                "198.51.100.9",
                "not-an-ip, 999.999.999.999"
        );

        assertNoErrors(response);
        String refreshToken = JsonPath.read(response, "$.data.login.refreshToken");
        assertEquals("198.51.100.9", storedIp(refreshToken));
    }

    private String loginWithRemoteAddress(String remoteAddress, String forwardedFor)
            throws Exception {
        Map<String, String> headers = forwardedFor == null
                ? null
                : Map.of("X-Forwarded-For", forwardedFor);
        return graphQl(
                LOGIN_MUTATION,
                Map.of("input", Map.of(
                        "usernameOrEmail", PostgresTestDatabase.SEED_USERNAME,
                        "password", PostgresTestDatabase.SEED_PASSWORD
                )),
                null,
                remoteAddress,
                headers
        );
    }
}
