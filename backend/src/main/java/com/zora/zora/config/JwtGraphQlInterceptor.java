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

    private static final Set<String> PUBLIC_MUTATIONS = Set.of(
            "login",
            "register",
            "sendRegistrationCode",
            "verifyRegistrationCode",
            "requestPasswordReset",
            "resetPassword"
    );

    private static final Set<String> REFRESH_MUTATIONS = Set.of("refreshToken");
    private static final Set<String> DESTRUCTIVE_MUTATIONS = Set.of(
            "removeServer", "createPdb", "dropPdb", "closePdb",
            "openPdb", "startExport", "startImport", "cancelJob", "deleteJob"
    );

    private final JwtService jwtService;

    public JwtGraphQlInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (isValidAccessToken(authorization)
                || isPublicAuthenticationOperation(request.getDocument(), request.getOperationName())
                || (isRefreshOperation(request.getDocument(), request.getOperationName())
                        && isValidRefreshToken(authorization))) {
            if (isDestructiveOperation(request.getDocument(), request.getOperationName())
                    && !isAdminAccessToken(authorization)) {
                ExecutionResult result = ExecutionResult.newExecutionResult()
                        .addError(GraphqlErrorBuilder.newError()
                                .message("Administrator role is required")
                                .extensions(Map.of("code", "FORBIDDEN"))
                                .build())
                        .build();
                return Mono.just(new WebGraphQlResponse(
                        new DefaultExecutionGraphQlResponse(request.toExecutionInput(), result)
                ));
            }

            Map<String, Object> context = new HashMap<>();
            String clientIp = ClientIpResolver.resolve(request.getRemoteAddress());
            if (clientIp != null) {
                context.put(CLIENT_IP_CONTEXT_KEY, clientIp);
            }
            request.configureExecutionInput(
                    (executionInput, builder) -> builder.graphQLContext(context).build()
            );

            return chain.next(request);
        }

        ExecutionResult result = ExecutionResult.newExecutionResult()
                .addError(GraphqlErrorBuilder.newError()
                        .message("A valid access token is required")
                        .extensions(Map.of("code", "UNAUTHENTICATED"))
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

    private boolean isValidAccessToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return false;

        String token = authorization.substring("Bearer ".length()).trim();
        if (token.isEmpty()) return false;

        try {
            Claims claims = jwtService.parseToken(token);
            String subject = claims.getSubject();
            return "access".equals(claims.get("type", String.class))
                    && subject != null
                    && UUID.fromString(subject).toString().equals(subject);
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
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

    private boolean isAdminAccessToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return false;
        try {
            Claims claims = jwtService.parseToken(authorization.substring("Bearer ".length()).trim());
            return "access".equals(claims.get("type", String.class))
                    && "admin".equals(claims.get("role", String.class));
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
