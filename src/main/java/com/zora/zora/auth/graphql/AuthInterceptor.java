package com.zora.zora.auth.graphql;

import com.zora.zora.auth.service.UserSessionService;
import org.springframework.http.HttpCookie;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.util.Optional;
import java.util.UUID;

@Component
public class AuthInterceptor implements WebGraphQlInterceptor {

    static final String AUTHENTICATED = AuthInterceptor.class.getName() + ".authenticated";

    private final UserSessionService sessionService;
    public AuthInterceptor(UserSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        String sessionId = readCookie(request, "session_id");
        String deviceId = readCookie(request, "device_id");
        String refreshToken = readCookie(request, "refresh_token");
        Optional<UUID> userId = activeUserId(sessionId, deviceId, refreshToken);
        request.configureExecutionInput((input, builder) ->
                builder.graphQLContext(context -> {
                    context.put(AUTHENTICATED, userId.isPresent());
                    userId.ifPresent(id -> context.put("sessionPrincipal", (Principal) id::toString));
                }).build());

        return chain.next(request);
    }

    private String readCookie(WebGraphQlRequest request, String name) {
        HttpCookie cookie = request.getCookies().getFirst(name);
        return cookie == null ? null : cookie.getValue();
    }

    private Optional<UUID> activeUserId(String sessionId, String deviceId, String refreshToken) {
        if (sessionId == null || sessionId.length() != 36 || deviceId == null || deviceId.length() != 36
                || refreshToken == null || refreshToken.isBlank()) {
            return Optional.empty();
        }
        UUID parsedSessionId;
        UUID parsedDeviceId;
        try {
            parsedSessionId = UUID.fromString(sessionId);
            parsedDeviceId = UUID.fromString(deviceId);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        return sessionService.findActiveUserId(parsedSessionId, parsedDeviceId, refreshToken);
    }
}
