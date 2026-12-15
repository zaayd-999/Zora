package com.zora.zora.auth.graphql;


import com.zora.zora.auth.dto.ChangePasswordInput;
import com.zora.zora.auth.dto.LoginInput;
import com.zora.zora.auth.dto.PasswordRecoveryInput;
import com.zora.zora.auth.dto.RegisterInput;
import com.zora.zora.auth.dto.ResetPasswordInput;
import com.zora.zora.auth.dto.VerifyResetCodeInput;
import com.zora.zora.auth.dto.AuthPayload;
import com.zora.zora.auth.dto.UserResponse;
import com.zora.zora.auth.service.AuthService;
import com.zora.zora.auth.service.SignupVerificationService;
import com.zora.zora.dto.RegistrationCodeInput;
import com.zora.zora.dto.VerifyRegistrationCodeInput;
import graphql.GraphQLContext;
import jakarta.validation.Valid;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import com.zora.zora.common.api.ApiResponse;

@Controller
public class AuthController {

    private final AuthService authService;
    private final SignupVerificationService signupVerificationService;

    public AuthController(AuthService authService, SignupVerificationService signupVerificationService) {
        this.authService = authService;
        this.signupVerificationService = signupVerificationService;
    }

    @QueryMapping
    public UserResponse me() {
        return authService.me();
    }

    @MutationMapping
    public ApiResponse<AuthPayload> register(@Argument @Valid RegisterInput input) {
        return authService.register(input);
    }

    @MutationMapping
    public boolean sendRegistrationCode(@Argument @Valid RegistrationCodeInput input) {
        return signupVerificationService.sendRegistrationCode(input.email());
    }

    @MutationMapping
    public String verifyRegistrationCode(@Argument @Valid VerifyRegistrationCodeInput input) {
        return signupVerificationService.verifyRegistrationCode(input.email(), input.code());
    }

    @MutationMapping
    public ApiResponse<AuthPayload> refreshToken() {
        return authService.refreshToken();
    }

    @MutationMapping
    public ApiResponse<AuthPayload> login(@Argument @Valid LoginInput input, GraphQLContext context) {
        ApiResponse<AuthPayload> response = authService.login(input);
        context.put(AuthInterceptor.AUTHENTICATED, true);
        return response;
    }

    @MutationMapping
    public ApiResponse<Boolean> passwordRecovery(@Argument @Valid PasswordRecoveryInput input) {
        return authService.passwordRecovery(input);
    }

    @MutationMapping
    public ApiResponse<Boolean> verifyResetCode(@Argument @Valid VerifyResetCodeInput input) {
        return authService.verifyResetCode(input);
    }

    @MutationMapping
    public ApiResponse<Boolean> resetPassword(@Argument @Valid ResetPasswordInput input) {
        return authService.resetPassword(input);
    }

    @MutationMapping
    public ApiResponse<AuthPayload> changePassword(@Argument @Valid ChangePasswordInput input) {
        return authService.changePassword(input);
    }

    @MutationMapping
    public ApiResponse<Boolean> logout(GraphQLContext context) {
        ApiResponse<Boolean> response = authService.logout();
        context.put(AuthInterceptor.AUTHENTICATED, false);
        return response;
    }
}
