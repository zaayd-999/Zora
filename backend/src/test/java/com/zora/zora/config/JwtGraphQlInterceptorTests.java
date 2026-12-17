package com.zora.zora.config;

import com.zora.zora.service.JwtService;
import graphql.ExecutionInput;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.http.HttpHeaders;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtGraphQlInterceptorTests {

    @Test
    void allowsOnlyLoginAndRegisterMutationsWithoutAuthentication() {
        assertTrue(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "mutation Login($input: LoginInput!) { login(input: $input) { accessToken } }",
                "Login"
        ));
        assertTrue(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "mutation Register { register(input: {username: \"u\", email: \"e\", password: \"p\"}) { accessToken } }",
                "Register"
        ));
        assertTrue(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "mutation SendCode { sendRegistrationCode(input: {email: \"u@example.com\"}) }",
                "SendCode"
        ));
        assertTrue(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "mutation VerifyCode { verifyRegistrationCode(input: {email: \"u@example.com\", code: \"123456\"}) }",
                "VerifyCode"
        ));
        assertFalse(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "query Servers { servers { id } }",
                "Servers"
        ));
        assertFalse(JwtGraphQlInterceptor.isPublicAuthenticationOperation(
                "mutation Mixed { login(input: {usernameOrEmail: \"u\", password: \"p\"}) { accessToken } addServer(input: {}) { id } }",
                "Mixed"
        ));
    }

    @Test
    void checksTheSelectedOperationAndResolvesAnonymousMutationsInFragments() {
        String document = """
                mutation Login { ...LoginFields }
                mutation ChangeServer { removeServer(id: "1") }
                fragment LoginFields on Mutation {
                  login(input: {usernameOrEmail: "u", password: "p"}) { accessToken }
                }
                """;

        assertTrue(JwtGraphQlInterceptor.isPublicAuthenticationOperation(document, "Login"));
        assertFalse(JwtGraphQlInterceptor.isPublicAuthenticationOperation(document, "ChangeServer"));
        assertFalse(JwtGraphQlInterceptor.isPublicAuthenticationOperation(document, null));
    }

    @Test
    void allowsAnonymousLoginButRejectsUnauthenticatedDataOperations() {
        JwtService jwtService = mock(JwtService.class);
        JwtGraphQlInterceptor interceptor = new JwtGraphQlInterceptor(jwtService);
        WebGraphQlInterceptor.Chain chain = mock(WebGraphQlInterceptor.Chain.class);

        WebGraphQlRequest loginRequest = request(
                "mutation Login { login(input: {usernameOrEmail: \"u\", password: \"p\"}) { accessToken } }",
                "Login",
                null
        );
        when(chain.next(loginRequest)).thenReturn(Mono.empty());
        interceptor.intercept(loginRequest, chain).block();
        verify(chain).next(loginRequest);

        WebGraphQlRequest protectedRequest = request(
                "query Servers { servers { id } }",
                "Servers",
                null
        );
        assertFalse(interceptor.intercept(protectedRequest, chain).block().getErrors().isEmpty());
        verify(chain, never()).next(protectedRequest);
    }

    @Test
    void acceptsOnlySignedAccessTokensForProtectedOperations() {
        JwtService jwtService = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        when(jwtService.parseToken("signed-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("access");
        when(claims.getSubject()).thenReturn("365c892e-08c9-4ad9-990f-d365ef14d525");

        JwtGraphQlInterceptor interceptor = new JwtGraphQlInterceptor(jwtService);
        WebGraphQlInterceptor.Chain chain = mock(WebGraphQlInterceptor.Chain.class);
        WebGraphQlRequest request = request(
                "query Servers { servers { id } }",
                "Servers",
                "Bearer signed-token"
        );
        when(chain.next(request)).thenReturn(Mono.empty());

        interceptor.intercept(request, chain).block();
        verify(chain).next(request);

        when(claims.get("type", String.class)).thenReturn("refresh");
        WebGraphQlRequest refreshRequest = request(
                "query Servers { servers { id } }",
                "Servers",
                "Bearer signed-token"
        );
        assertFalse(interceptor.intercept(refreshRequest, chain).block().getErrors().isEmpty());
        verify(chain, never()).next(refreshRequest);
    }

    @Test
    void principalEditsRequireAdministratorRole() {
        JwtService jwtService = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        when(jwtService.parseToken("signed-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("access");
        when(claims.getSubject()).thenReturn("365c892e-08c9-4ad9-990f-d365ef14d525");
        when(claims.get("role", String.class)).thenReturn("viewer");
        JwtGraphQlInterceptor interceptor = new JwtGraphQlInterceptor(jwtService);
        WebGraphQlInterceptor.Chain chain = mock(WebGraphQlInterceptor.Chain.class);
        WebGraphQlRequest edit = request("mutation { editOraclePrincipal(serverId: \"1\", kind: USER, name: \"APP\", action: LOCK, adminPassword: \"test\") }", null, "Bearer signed-token");
        assertFalse(interceptor.intercept(edit, chain).block().getErrors().isEmpty());
        verify(chain, never()).next(edit);
        when(claims.get("role", String.class)).thenReturn("admin");
        when(chain.next(edit)).thenReturn(Mono.empty());
        interceptor.intercept(edit, chain).block();
        verify(chain).next(edit);
    }

    @Test
    void migrationMutationsRequireAdministratorRole() {
        JwtService jwtService = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        when(jwtService.parseToken("signed-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("access");
        when(claims.getSubject()).thenReturn("365c892e-08c9-4ad9-990f-d365ef14d525");
        when(claims.get("role", String.class)).thenReturn("viewer");
        JwtGraphQlInterceptor interceptor = new JwtGraphQlInterceptor(jwtService);
        WebGraphQlInterceptor.Chain chain = mock(WebGraphQlInterceptor.Chain.class);
        for (String field : java.util.List.of("startMigration", "migrationJobAction", "migrationDirectory", "migrationClonePdb", "migrationRecompile", "migrationTablespaceState", "startMigrationTransfer")) {
            WebGraphQlRequest mutation = request("mutation { " + field + " }", null, "Bearer signed-token");
            assertFalse(interceptor.intercept(mutation, chain).block().getErrors().isEmpty());
            verify(chain, never()).next(mutation);
        }
    }

    private static WebGraphQlRequest request(String document, String operationName, String authorization) {
        WebGraphQlRequest request = mock(WebGraphQlRequest.class);
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null) headers.set(HttpHeaders.AUTHORIZATION, authorization);
        when(request.getDocument()).thenReturn(document);
        when(request.getOperationName()).thenReturn(operationName);
        when(request.getHeaders()).thenReturn(headers);
        when(request.toExecutionInput()).thenReturn(
                ExecutionInput.newExecutionInput().query(document).build()
        );
        return request;
    }
}
