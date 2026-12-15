package com.zora.zora.auth.graphql;

import com.zora.zora.common.error.ApiException;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationFieldFetchParameters;
import graphql.schema.DataFetcher;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;
import com.zora.zora.config.JwtGraphQlInterceptor;

import java.util.Set;

@Component
public class AuthInstrumentation extends SimplePerformantInstrumentation {

    private static final Set<String> GUEST_MUTATIONS = Set.of(
            "login", "register", "sendRegistrationCode", "verifyRegistrationCode");
    private static final Set<String> RECOVERY_MUTATIONS = Set.of(
            "passwordRecovery", "verifyResetCode", "resetPassword");

    @Override
    public DataFetcher<?> instrumentDataFetcher(DataFetcher<?> fetcher,
            InstrumentationFieldFetchParameters parameters, InstrumentationState state) {
        if (parameters.getExecutionStepInfo().getPath().getLevel() != 1) {
            return fetcher;
        }

        return environment -> {
            String field = environment.getFieldDefinition().getName();
            boolean mutation = environment.getParentType() == environment.getGraphQLSchema().getMutationType();
            boolean guestOnly = mutation && GUEST_MUTATIONS.contains(field);
            boolean recovery = mutation && RECOVERY_MUTATIONS.contains(field);
            boolean logout = mutation && "logout".equals(field);
            boolean refresh = mutation && "refreshToken".equals(field);
            boolean authenticated = Boolean.TRUE.equals(
                    environment.getGraphQlContext().get(AuthInterceptor.AUTHENTICATED))
                    || environment.getGraphQlContext().hasKey(
                    JwtGraphQlInterceptor.AUTHENTICATED_USER_ID_CONTEXT_KEY);

            if (guestOnly && authenticated) {
                throw new ApiException("User is already logged in", "ALREADY_LOGGED_IN", ErrorType.BAD_REQUEST);
            }
            if (!guestOnly && !recovery && !logout && !refresh && !authenticated) {
                throw new ApiException("Login required", "UNAUTHENTICATED", ErrorType.UNAUTHORIZED);
            }
            return fetcher.get(environment);
        };
    }
}
