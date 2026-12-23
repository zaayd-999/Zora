package com.zora.zora;

import com.zora.zora.auth.service.UserSessionService;
import com.zora.zora.auth.dto.CreatedSession;
import com.zora.zora.auth.model.User;
import com.zora.zora.auth.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;
import java.time.Instant;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;

@SpringBootTest
@AutoConfigureMockMvc
class ZoraApplicationTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserSessionService sessionService;

    @MockitoBean
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void contextLoads() {
    }

    @Test
    void guestsCannotQueryProtectedFieldsThroughFragments() throws Exception {
        graphql("""
                {"query":"query { ...Protected } fragment Protected on Query { alias: message }"}
                """)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void serversRequiresAnActiveSessionAndListsOnlyOwnedProfiles() throws Exception {
        String query = """
                {"query":"{ oracleServers { id name host port serviceName oracleSid oracleHome username sshServerId status createdAt verifiedAt } }"}
                """;
        graphql(query).andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
        UUID session = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        User user = new User();
        user.setId(UUID.randomUUID());
        when(sessionService.findActiveUserId(session, device, "secret")).thenReturn(Optional.of(user.getId()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        graphql(query, new Cookie("session_id", session.toString()), new Cookie("device_id", device.toString()),
                new Cookie("refresh_token", "secret"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.oracleServers").isEmpty());
    }

    @Test
    void meReturnsTheUserFromTheActiveSession() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("user");
        user.setEmail("user@example.com");
        user.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        when(sessionService.findActiveUserId(sessionId, deviceId, "session-secret")).thenReturn(Optional.of(user.getId()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        String query = """
                {"query":"{ me { id username email createdAt } }"}
                """;
        graphql(query, new Cookie("session_id", sessionId.toString()),
                new Cookie("device_id", deviceId.toString()), new Cookie("refresh_token", "session-secret"))
                .andExpect(jsonPath("$.data.me.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.data.me.username").value("user"))
                .andExpect(jsonPath("$.data.me.email").value("user@example.com"))
                .andExpect(jsonPath("$.data.me.createdAt").value("2026-01-01T00:00:00Z"));
        graphql(query).andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void loginWithOnlyADeviceCookieIssuesNewSessionCookies() throws Exception {
        UUID deviceId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("user");
        user.setEmail("user@example.com");
        user.setPasswordHash(passwordEncoder.encode("password"));
        user.setCreatedAt(Instant.now());
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(user));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(sessionService.createSession(user.getId(), deviceId))
                .thenReturn(new CreatedSession(sessionId, deviceId, "new-session-secret"));

        graphql("""
                {"query":"mutation ($input: LoginInput!) { login(input: $input) { extras { code } } }",
                 "variables":{"input":{"usernameOrEmail":"user","password":"password"}}}
                """, new Cookie("device_id", deviceId.toString()))
                .andExpect(jsonPath("$.data.login.extras.code").value("AUTH_LOGIN_SUCCESS"))
                .andExpect(cookie().value("session_id", sessionId.toString()))
                .andExpect(cookie().value("refresh_token", "new-session-secret"));
    }

    @Test
    void activeSessionAllowsQueriesAndBlocksLoginAndRegistration() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        when(sessionService.findActiveUserId(sessionId, deviceId, "session-secret")).thenReturn(Optional.of(UUID.randomUUID()));
        Cookie[] cookies = {
                new Cookie("session_id", sessionId.toString()),
                new Cookie("device_id", deviceId.toString()),
                new Cookie("refresh_token", "session-secret")
        };

        graphql("""
                {"query":"{ message }"}
                """, cookies)
                .andExpect(jsonPath("$.errors").doesNotExist());
        graphql("""
                {"query":"mutation { alias: login(input: {usernameOrEmail: \\"user\\", password: \\"password\\"}) { extras { code } } }"}
                """, cookies)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("ALREADY_LOGGED_IN"));
        graphql("""
                {"query":"mutation { register(input: {username: \\"user\\", email: \\"user@example.com\\", password: \\"password\\"}) { extras { code } } }"}
                """, cookies)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("ALREADY_LOGGED_IN"));
    }

    @Test
    void logoutRevokesTheCurrentSessionAndExpiresItsCookies() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        when(sessionService.revokeSession(sessionId, deviceId, "session-secret")).thenReturn(true);

        graphql("""
                {"query":"mutation { logout { data } }"}
                """, new Cookie("session_id", sessionId.toString()),
                new Cookie("device_id", deviceId.toString()), new Cookie("refresh_token", "session-secret"))
                .andExpect(jsonPath("$.data.logout.data").value(true))
                .andExpect(cookie().maxAge("session_id", 0))
                .andExpect(cookie().maxAge("refresh_token", 0));

        verify(sessionService).revokeSession(sessionId, deviceId, "session-secret");
    }

    @Test
    void logoutRejectsMissingSessionCookies() throws Exception {
        graphql("""
                {"query":"mutation { logout { data } }"}
                """)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void logoutRejectsReplayOfRevokedSessionCookies() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        when(sessionService.revokeSession(sessionId, deviceId, "session-secret")).thenReturn(true, false);
        Cookie[] cookies = {
                new Cookie("session_id", sessionId.toString()),
                new Cookie("device_id", deviceId.toString()),
                new Cookie("refresh_token", "session-secret")
        };
        String mutation = """
                {"query":"mutation { logout { data } }"}
                """;

        graphql(mutation, cookies).andExpect(jsonPath("$.data.logout.data").value(true));
        graphql(mutation, cookies)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void passwordResetRequiresTheCredentialFromCodeVerification() throws Exception {
        graphql("""
                {"query":"mutation ($input: ResetPasswordInput!) { resetPassword(input: $input) { data } }",
                 "variables":{"input":{"usernameOrEmail":"user","password":"new-password"}}}
                """)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("INVALID_OR_EXPIRED_CODE"));
    }

    private ResultActions graphql(String body, Cookie... cookies) throws Exception {
        var request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        ResultActions response = mvc.perform(request);
        MvcResult result = response.andReturn();
        return result.getRequest().isAsyncStarted() ? mvc.perform(asyncDispatch(result)) : response;
    }
}
