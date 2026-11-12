package com.oranexus.oranexus.exception;

import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

@Component
public class GraphQlExceptionHandler extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {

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
