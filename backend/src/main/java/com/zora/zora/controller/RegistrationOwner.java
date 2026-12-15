package com.zora.zora.controller;

import com.zora.zora.config.JwtGraphQlInterceptor;
import com.zora.zora.exception.UnauthenticatedException;
import graphql.GraphQLContext;
import java.util.UUID;

final class RegistrationOwner {
    private RegistrationOwner() {}

    static UUID from(GraphQLContext context) {
        String subject = context.get(JwtGraphQlInterceptor.AUTHENTICATED_USER_ID_CONTEXT_KEY);
        if (subject == null) throw new UnauthenticatedException();
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            throw new UnauthenticatedException();
        }
    }
}
