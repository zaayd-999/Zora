package com.zora.zora.integration;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import com.zora.zora.service.JwtService;
import com.zora.zora.service.MailService;
import com.zora.zora.support.PostgresTestDatabase;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared plumbing for the authentication integration tests. Every test runs
 * against a real PostgreSQL database created by {@link PostgresTestDatabase};
 * nothing here touches the live database.
 */
abstract class AuthIntegrationTestSupport {

    protected static final String LOGIN_MUTATION = """
            mutation Login($input: LoginInput!) {
              login(input: $input) {
                data {
                  accessToken
                  user { id username email createdAt role }
                }
              }
            }
            """;

    protected static final String ME_QUERY = """
            query Me {
              me { id username email createdAt role }
            }
            """;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @MockitoBean
    protected MailService mailService;

    private String sessionCookies;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        PostgresTestDatabase database = PostgresTestDatabase.get();
        registry.add("spring.datasource.url", database::jdbcUrl);
        registry.add("spring.datasource.username", database::username);
        registry.add("spring.datasource.password", database::password);
    }

    @BeforeEach
    void resetDatabase() {
        sessionCookies = null;
        jdbcTemplate.update("DELETE FROM user_sessions");
        jdbcTemplate.update("DELETE FROM email_verification_codes");
        jdbcTemplate.update("DELETE FROM users WHERE username <> ?", PostgresTestDatabase.SEED_USERNAME);
        jdbcTemplate.update(
                "UPDATE users SET password_hash = ?, role = 'admin' WHERE username = ?",
                PostgresTestDatabase.SEED_PASSWORD_HASH,
                PostgresTestDatabase.SEED_USERNAME
        );
    }

    protected String login(String usernameOrEmail, String password) throws Exception {
        return graphQl(
                LOGIN_MUTATION,
                Map.of("input", Map.of(
                        "usernameOrEmail", usernameOrEmail,
                        "password", password
                )),
                null
        );
    }

    protected String graphQl(String query, Map<String, Object> variables, String token) throws Exception {
        return graphQl(query, variables, token, null, null);
    }

    protected String graphQl(
            String query,
            Map<String, Object> variables,
            String token,
            String remoteAddress,
            Map<String, String> headers
    ) throws Exception {
        MockHttpServletRequestBuilder builder = post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(requestBody(query, variables));

        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (remoteAddress != null) {
            builder.with(request -> {
                request.setRemoteAddr(remoteAddress);
                return request;
            });
        }
        if (headers != null) {
            headers.forEach(builder::header);
        }
        if (sessionCookies != null) {
            builder.header(HttpHeaders.COOKIE, sessionCookies);
        }

        MvcResult result = mockMvc.perform(builder)
                .andExpect(status().isOk())
                .andReturn();
        if (query.contains("login(input:")) {
            sessionCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                    .map(header -> header.split(";", 2)[0])
                    .reduce((first, second) -> first + "; " + second)
                    .orElse(null);
        }
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    protected String storedIp(String refreshToken) {
        return jdbcTemplate.queryForObject(
                "SELECT ip_address FROM user_sessions WHERE refresh_token_hash = ?",
                String.class,
                sha256(refreshToken)
        );
    }

    protected String expiredAccessToken(UUID userId) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .claim("username", PostgresTestDatabase.SEED_USERNAME)
                .claim("role", "admin")
                .claim("type", "access")
                .issuedAt(new Date(now.getTime() - 120_000))
                .expiration(new Date(now.getTime() - 60_000))
                .signWith(privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    protected String refreshJwt(UUID userId) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .claim("role", "admin")
                .claim("type", "refresh")
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 60_000))
                .signWith(privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    protected static void assertNoErrors(String response) {
        assertFalse(hasErrors(response), () -> "GraphQL returned errors: " + response);
    }

    protected static void assertUnauthenticated(String response) {
        assertTrue(hasErrors(response), () -> "Expected a GraphQL error: " + response);
        Map<String, Object> error = firstError(response);
        Map<String, Object> extensions = extensions(error);
        assertEquals("UNAUTHENTICATED", extensions.get("code"), () -> "Wrong error code: " + response);
        String message = String.valueOf(error.get("message"));
        assertFalse(
                message.contains("INTERNAL_ERROR"),
                () -> "UNAUTHENTICATED must not surface as INTERNAL_ERROR: " + response
        );
    }

    protected static void assertErrorContains(String response, String fragment) {
        assertTrue(hasErrors(response), () -> "Expected a GraphQL error: " + response);
        String message = String.valueOf(firstError(response).get("message"));
        assertTrue(
                message.toLowerCase().contains(fragment.toLowerCase()),
                () -> "Expected error containing '" + fragment + "' but was: " + response
        );
    }

    protected static boolean hasErrors(String response) {
        try {
            List<?> errors = JsonPath.read(response, "$.errors");
            return errors != null && !errors.isEmpty();
        } catch (PathNotFoundException exception) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstError(String response) {
        List<Map<String, Object>> errors = JsonPath.read(response, "$.errors");
        return errors.get(0);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extensions(Map<String, Object> error) {
        Object extensions = error.get("extensions");
        return extensions instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    protected static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static PrivateKey privateKey() {
        try {
            Path path = Path.of("src", "main", "resources", "keys", "private.pem");
            if (!Files.isRegularFile(path)) {
                path = Path.of("backend", "src", "main", "resources", "keys", "private.pem");
            }
            String pem = Files.readString(path)
                    .replaceAll("-----(BEGIN|END) [A-Z ]+-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(pem);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load the test signing key", exception);
        }
    }

    private static String requestBody(String query, Map<String, Object> variables) {
        StringBuilder body = new StringBuilder("{\"query\":\"")
                .append(escape(query))
                .append('"');
        if (variables != null) {
            body.append(",\"variables\":").append(toJson(variables));
        }
        return body.append('}').toString();
    }

    private static String toJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String string) {
            return "\"" + escape(string) + "\"";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder json = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    json.append(',');
                }
                first = false;
                json.append('"')
                        .append(escape(String.valueOf(entry.getKey())))
                        .append("\":")
                        .append(toJson(entry.getValue()));
            }
            return json.append('}').toString();
        }
        if (value instanceof Iterable<?> iterable) {
            StringBuilder json = new StringBuilder("[");
            boolean first = true;
            for (Object item : iterable) {
                if (!first) {
                    json.append(',');
                }
                first = false;
                json.append(toJson(item));
            }
            return json.append(']').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON value: " + value);
    }

    private static String escape(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
