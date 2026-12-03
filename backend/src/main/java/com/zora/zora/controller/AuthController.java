package com.zora.zora.controller;

import com.zora.zora.config.JwtGraphQlInterceptor;
import com.zora.zora.dto.AuthPayload;
import com.zora.zora.dto.LoginInput;
import com.zora.zora.dto.RegistrationCodeInput;
import com.zora.zora.dto.RegisterInput;
import com.zora.zora.dto.VerifyRegistrationCodeInput;
import com.zora.zora.dto.AuthUser;
import com.zora.zora.dto.RequestPasswordResetInput;
import com.zora.zora.dto.ResetPasswordInput;
import com.zora.zora.service.AuthService;
import graphql.GraphQLContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @MutationMapping
    public boolean sendRegistrationCode(@Argument @Valid RegistrationCodeInput input) {
        return authService.sendRegistrationCode(input);
    }

    @MutationMapping
    public String verifyRegistrationCode(@Argument @Valid VerifyRegistrationCodeInput input) {
        return authService.verifyRegistrationCode(input);
    }

    @MutationMapping
    public AuthPayload register(@Argument @Valid RegisterInput input, GraphQLContext context) {
        return authService.register(input, clientIp(context));
    }

    @MutationMapping
    public AuthPayload login(@Argument @Valid LoginInput input, GraphQLContext context) {
        return authService.login(input, clientIp(context));
    }

    @MutationMapping
    public AuthPayload refreshToken(@Argument String refreshToken) {
        return authService.refreshToken(refreshToken);
    }

    @MutationMapping
    public boolean logout(@Argument String refreshToken) {
        return authService.logout(refreshToken);
    }

    @QueryMapping
    public AuthUser me(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        String accessToken = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length()).trim()
                : "";
        return authService.me(accessToken);
    }

    @MutationMapping
    public boolean requestPasswordReset(@Argument @Valid RequestPasswordResetInput input) {
        return authService.requestPasswordReset(input);
    }

    @MutationMapping
    public AuthPayload resetPassword(@Argument @Valid ResetPasswordInput input, GraphQLContext context) {
        return authService.resetPassword(input, clientIp(context));
    }

    private static String clientIp(GraphQLContext context) {
        return context.get(JwtGraphQlInterceptor.CLIENT_IP_CONTEXT_KEY);
    }
}
