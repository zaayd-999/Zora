package com.zora.zora.auth.service;

import com.zora.zora.auth.dto.CreatedSession;
import com.zora.zora.auth.dto.LoginInput;
import com.zora.zora.auth.dto.PasswordRecoveryInput;
import com.zora.zora.auth.dto.RegisterInput;
import com.zora.zora.auth.model.User;
import com.zora.zora.auth.repository.UserRepository;
import com.zora.zora.auth.repository.UserVerificationCodeRepository;
import com.zora.zora.service.MailService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceSessionTests {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtService jwt = mock(JwtService.class);
    private final UserSessionService sessions = mock(UserSessionService.class);
    private final UserVerificationCodeRepository codes = mock(UserVerificationCodeRepository.class);
    private final JdbcAggregateTemplate jdbc = mock(JdbcAggregateTemplate.class);
    private final MailService mail = mock(MailService.class);
    private final SignupVerificationService signup = mock(SignupVerificationService.class);
    private final AuthService auth = new AuthService(users, encoder, jwt, sessions, codes, jdbc, mail, signup);
    private MockHttpServletResponse response;

    @BeforeEach
    void setUpRequest() {
        response = new MockHttpServletResponse();
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest(), response));
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void loginIssuesCookieSessionAndKeepsAdminRole() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("admin");
        user.setEmail("admin@example.test");
        user.setPasswordHash("stored-hash");
        user.setRole("admin");
        when(users.findByUsername("admin")).thenReturn(Optional.of(user));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(encoder.matches("password", "stored-hash")).thenReturn(true);
        when(sessions.createSession(eq(user.getId()), any())).thenReturn(
                new CreatedSession(UUID.randomUUID(), UUID.randomUUID(), "secret-refresh"));
        when(jwt.generateAccessToken(user)).thenReturn("access-token");

        var result = auth.login(new LoginInput("admin", "password"));

        assertEquals("access-token", result.data().accessToken());
        assertEquals("admin", result.data().user().role());
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(cookie -> cookie.startsWith("session_id=")));
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(cookie -> cookie.startsWith("refresh_token=")));
    }

    @Test
    void registrationRequiresVerificationAndAssignsViewerRole() {
        when(encoder.encode("password123")).thenReturn("stored-hash");
        when(jdbc.insert(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessions.createSession(any(UUID.class), any())).thenReturn(
                new CreatedSession(UUID.randomUUID(), UUID.randomUUID(), "secret-refresh"));
        when(jwt.generateAccessToken(any(User.class))).thenReturn("access-token");

        var result = auth.register(new RegisterInput(
                "newuser", "USER@example.test", "password123", "verified-email-token"));

        verify(signup).validateRegistrationToken("user@example.test", "verified-email-token");
        assertNotNull(result.data().user().id());
        assertEquals("viewer", result.data().user().role());
        assertEquals("access-token", result.data().accessToken());
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(cookie -> cookie.startsWith("refresh_token=")));
    }

    @Test
    void recoveryEmailsCodeOnlyForAnExistingAccount() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("member@example.test");
        when(users.findByEmail("member@example.test")).thenReturn(Optional.of(user));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(codes.findLatestPasswordRecoveryCode(user.getId())).thenReturn(Optional.empty());

        assertTrue(auth.passwordRecovery(new PasswordRecoveryInput("MEMBER@example.test")).data());
        verify(mail).sendRecoveryCode(eq("member@example.test"),
                argThat(code -> code.matches("\\d{12}")));
        assertTrue(auth.passwordRecovery(new PasswordRecoveryInput("unknown@example.test")).data());
        verify(mail, never()).sendRecoveryCode(eq("unknown@example.test"), any(String.class));
    }
}
