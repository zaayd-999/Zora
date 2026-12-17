package com.zora.zora.exception;

import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.Map;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GraphQlExceptionHandler extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {

        if (ex instanceof UnauthenticatedException) {
            return GraphqlErrorBuilder.newError(env)
                    .message(ex.getMessage())
                    .extensions(Map.of("code", "UNAUTHENTICATED"))
                    .build();
        }

        if (ex instanceof IllegalArgumentException) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.ValidationError)
                    .message(ex.getMessage())
                    .build();
        }

        if (ex instanceof SQLException sqlEx) {
            String detail = sqlEx.getMessage();
            // ORA- error codes are safe to surface; strip the full stack
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.ExecutionAborted)
                    .message("Database error" + (detail != null ? ": " + detail : "."))
                    .build();
        }

        // Everything else stays as INTERNAL_ERROR (Spring default)
        return null;
    }
}
