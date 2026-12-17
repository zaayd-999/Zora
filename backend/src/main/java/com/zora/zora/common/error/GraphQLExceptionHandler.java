package com.zora.zora.common.error;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;

import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.validation.ConstraintViolationException;

import java.util.Map;
import java.sql.SQLException;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class GraphQLExceptionHandler
        extends DataFetcherExceptionResolverAdapter {
    private static final Logger log = LoggerFactory.getLogger(GraphQLExceptionHandler.class);

    @Override
    protected GraphQLError resolveToSingleError(
            Throwable ex,
            DataFetchingEnvironment env) {

        if (ex instanceof ApiException apiException) {
            return GraphqlErrorBuilder.newError(env)
                    .message(apiException.getMessage())
                    .errorType(apiException.getErrorType())
                    .extensions(Map.of(
                            "code", apiException.getCode()
                    ))
                    .build();
        }

        if (ex instanceof ConstraintViolationException) {
            return GraphqlErrorBuilder.newError(env)
                    .message("Required fields are missing or invalid.")
                    .errorType(ErrorType.BAD_REQUEST)
                    .extensions(Map.of(
                            "code", "MISSING_REQUIRED_FIELD"
                    ))
                    .build();
        }

        if (ex instanceof DataAccessException databaseError) {
            Throwable cause = databaseError.getMostSpecificCause();
            String sqlState = cause instanceof SQLException sqlException ? sqlException.getSQLState() : null;
            log.error("GraphQL database failure in {}: {} (SQLSTATE {})",
                    env.getField().getName(), databaseError.getClass().getSimpleName(), sqlState);
            boolean missingSchema = "42703".equals(sqlState) || "42P01".equals(sqlState);
            return GraphqlErrorBuilder.newError(env)
                    .message(missingSchema
                            ? "Zora's database schema is incomplete. Contact the administrator to apply the required migrations."
                            : "Zora could not access its database. Please try again or contact the administrator.")
                    .errorType(ErrorType.INTERNAL_ERROR)
                    .extensions(Map.of("code", missingSchema ? "DATABASE_SCHEMA_INCOMPLETE" : "DATABASE_ACCESS_FAILED"))
                    .build();
        }

        log.error("Unexpected GraphQL failure in {}: {}", env.getField().getName(), ex.getClass().getName());
        return GraphqlErrorBuilder.newError(env)
                .message("An unexpected error occurred.")
                .errorType(ErrorType.INTERNAL_ERROR)
                .extensions(Map.of(
                        "code", "INTERNAL_SERVER_ERROR"
                ))
                .build();
    }
}
