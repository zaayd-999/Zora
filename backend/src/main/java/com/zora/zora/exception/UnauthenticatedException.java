package com.zora.zora.exception;

/**
 * Raised when an authenticated GraphQL field cannot identify the current user.
 * The GraphQL exception handler maps this to a clean UNAUTHENTICATED error.
 */
public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException() {
        super("A valid access token is required");
    }
}
