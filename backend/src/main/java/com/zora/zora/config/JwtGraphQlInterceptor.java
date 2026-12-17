package com.zora.zora.config;

import com.zora.zora.service.JwtService;
import com.zora.zora.util.ClientIpResolver;
import graphql.ExecutionResult;
import graphql.GraphqlErrorBuilder;
import graphql.language.Document;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.OperationDefinition;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import graphql.parser.InvalidSyntaxException;
import graphql.parser.Parser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpHeaders;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.graphql.support.DefaultExecutionGraphQlResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtGraphQlInterceptor implements WebGraphQlInterceptor {

    public static final String CLIENT_IP_CONTEXT_KEY = "clientIp";
    public static final String AUTHENTICATED_USER_ID_CONTEXT_KEY = "authenticatedUserId";

    private static final Set<String> PUBLIC_MUTATIONS = Set.of(
            "login",
            "register",
            "sendRegistrationCode",
            "verifyRegistrationCode",
            "passwordRecovery",
            "verifyResetCode",
            "resetPassword",
            "refreshToken",
            "logout"
    );

    private static final Set<String> REFRESH_MUTATIONS = Set.of("refreshToken");
    private static final Set<String> DESTRUCTIVE_MUTATIONS = Set.of(
            "removeServer", "createPdb", "dropPdb", "closePdb",
            "openPdb", "savePdbState", "startExport", "startImport", "cancelJob", "deleteJob", "editOraclePrincipal",
            "startMigration", "migrationJobAction", "migrationDirectory", "migrationClonePdb", "migrationRecompile",
            "migrationTablespaceState", "startMigrationTransfer"
    );

    private final JwtService jwtService;

    public JwtGraphQlInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        Claims accessClaims = parseAccessClaims(authorization);

        boolean publicOperation = isPublicAuthenticationOperation(
                request.getDocument(), request.getOperationName());
        boolean refreshOperation = isRefreshOperation(
                request.getDocument(), request.getOperationName());
        boolean validRefresh = refreshOperation && isValidRefreshToken(authorization);

        if (accessClaims == null && !publicOperation && !validRefresh) {
            return error(request, "A valid access token is required", "UNAUTHENTICATED");
        }

        if (isDestructiveOperation(request.getDocument(), request.getOperationName())
                && (accessClaims == null
                        || !"admin".equals(accessClaims.get("role", String.class)))) {
            return error(request, "Administrator role is required", "FORBIDDEN");
        }

        Map<String, Object> context = new HashMap<>();
        String clientIp = ClientIpResolver.resolve(request.getRemoteAddress());
        if (clientIp != null) {
            context.put(CLIENT_IP_CONTEXT_KEY, clientIp);
        }
        if (accessClaims != null) {
            context.put(AUTHENTICATED_USER_ID_CONTEXT_KEY, accessClaims.getSubject());
        }
        request.configureExecutionInput(
                (executionInput, builder) -> builder.graphQLContext(context).build()
        );

        return chain.next(request);
    }

    private Mono<WebGraphQlResponse> error(
            WebGraphQlRequest request,
            String message,
            String code
    ) {
        ExecutionResult result = ExecutionResult.newExecutionResult()
                .addError(GraphqlErrorBuilder.newError()
                        .message(message)
                        .extensions(Map.of("code", code))
                        .build())
                .build();
        return Mono.just(new WebGraphQlResponse(
                new DefaultExecutionGraphQlResponse(request.toExecutionInput(), result)
        ));
    }

    static boolean isPublicAuthenticationOperation(String documentText, String operationName) {
        if (documentText == null || documentText.isBlank()) return false;

        Document document;
        try {
            document = new Parser().parseDocument(documentText);
        } catch (InvalidSyntaxException exception) {
            return false;
        }

        List<OperationDefinition> operations =
                document.getDefinitionsOfType(OperationDefinition.class);
        OperationDefinition selectedOperation = selectOperation(operations, operationName);

        if (selectedOperation == null
                || selectedOperation.getOperation() != OperationDefinition.Operation.MUTATION) {
            return false;
        }

        Map<String, FragmentDefinition> fragments = new HashMap<>();
        document.getDefinitionsOfType(FragmentDefinition.class)
                .forEach(fragment -> fragments.put(fragment.getName(), fragment));

        return containsOnlyPublicMutations(
                selectedOperation.getSelectionSet(),
                fragments,
                new HashSet<>(),
                PUBLIC_MUTATIONS
        );
    }

    static boolean isRefreshOperation(String documentText, String operationName) {
        if (documentText == null || documentText.isBlank()) return false;
        Document document;
        try {
            document = new Parser().parseDocument(documentText);
        } catch (InvalidSyntaxException exception) {
            return false;
        }
        List<OperationDefinition> operations =
                document.getDefinitionsOfType(OperationDefinition.class);
        OperationDefinition selectedOperation = selectOperation(operations, operationName);
        if (selectedOperation == null
                || selectedOperation.getOperation() != OperationDefinition.Operation.MUTATION) {
            return false;
        }
        Map<String, FragmentDefinition> fragments = new HashMap<>();
        document.getDefinitionsOfType(FragmentDefinition.class)
                .forEach(fragment -> fragments.put(fragment.getName(), fragment));
        return containsOnlyPublicMutations(
                selectedOperation.getSelectionSet(),
                fragments,
                new HashSet<>(),
                REFRESH_MUTATIONS
        );
    }

    private static OperationDefinition selectOperation(
            List<OperationDefinition> operations,
            String operationName
    ) {
        if (operationName != null && !operationName.isBlank()) {
            return operations.stream()
                    .filter(operation -> operationName.equals(operation.getName()))
                    .findFirst()
                    .orElse(null);
        }

        return operations.size() == 1 ? operations.getFirst() : null;
    }

    private static boolean containsOnlyPublicMutations(
            SelectionSet selectionSet,
            Map<String, FragmentDefinition> fragments,
            Set<String> visitedFragments,
            Set<String> allowedMutations
    ) {
        if (selectionSet == null) return false;

        for (Selection<?> selection : selectionSet.getSelections()) {
            if (selection instanceof Field field) {
                if (!allowedMutations.contains(field.getName())) return false;
            } else if (selection instanceof InlineFragment inlineFragment) {
                if (!containsOnlyPublicMutations(
                        inlineFragment.getSelectionSet(),
                        fragments,
                        visitedFragments,
                        allowedMutations
                )) {
                    return false;
                }
            } else if (selection instanceof FragmentSpread fragmentSpread) {
                FragmentDefinition fragment = fragments.get(fragmentSpread.getName());
                if (fragment == null) return false;
                if (visitedFragments.add(fragment.getName())
                        && !containsOnlyPublicMutations(
                                fragment.getSelectionSet(),
                                fragments,
                                visitedFragments,
                                allowedMutations
                        )) {
                    return false;
                }
            } else {
                return false;
            }
        }

        return !selectionSet.getSelections().isEmpty();
    }

    private Claims parseAccessClaims(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return null;

        String token = authorization.substring("Bearer ".length()).trim();
        if (token.isEmpty()) return null;

        try {
            Claims claims = jwtService.parseToken(token);
            String subject = claims.getSubject();
            if (!"access".equals(claims.get("type", String.class))
                    || subject == null
                    || !UUID.fromString(subject).toString().equals(subject)) {
                return null;
            }
            return claims;
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }

    private boolean isValidRefreshToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return false;
        String token = authorization.substring("Bearer ".length()).trim();
        if (token.isEmpty()) return false;
        try {
            Claims claims = jwtService.parseToken(token);
            return "refresh".equals(claims.get("type", String.class))
                    && claims.getSubject() != null;
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    static boolean isDestructiveOperation(String documentText, String operationName) {
        if (documentText == null || documentText.isBlank()) return false;
        try {
            Document document = new Parser().parseDocument(documentText);
            List<OperationDefinition> operations =
                    document.getDefinitionsOfType(OperationDefinition.class);
            OperationDefinition selectedOperation = selectOperation(operations, operationName);
            if (selectedOperation == null) return false;
            Map<String, FragmentDefinition> fragments = new HashMap<>();
            document.getDefinitionsOfType(FragmentDefinition.class)
                    .forEach(fragment -> fragments.put(fragment.getName(), fragment));
            return containsOnlyPublicMutations(
                    selectedOperation.getSelectionSet(),
                    fragments,
                    new HashSet<>(),
                    DESTRUCTIVE_MUTATIONS
            );
        } catch (InvalidSyntaxException exception) {
            return false;
        }
    }
}
