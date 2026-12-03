package com.zora.zora.integration;

import com.jayway.jsonpath.JsonPath;
import com.zora.zora.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * Bug 3: registration codes and recovery codes are stored in one table and must
 * be filtered by purpose. New accounts must always receive the viewer role.
 */
@EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class SignupIntegrationTests extends AuthIntegrationTestSupport {

    private static final String SEND_CODE = """
            mutation SendCode($input: RegistrationCodeInput!) {
              sendRegistrationCode(input: $input)
            }
            """;

    private static final String VERIFY_CODE = """
            mutation VerifyCode($input: VerifyRegistrationCodeInput!) {
              verifyRegistrationCode(input: $input)
            }
            """;

    private static final String REGISTER = """
            mutation Register($input: RegisterInput!) {
              register(input: $input) {
                accessToken
                refreshToken
                user { id username email createdAt role }
              }
            }
            """;

    private static final String RESET_PASSWORD = """
            mutation ResetPassword($input: ResetPasswordInput!) {
              resetPassword(input: $input) {
                accessToken
                user { id username role }
              }
            }
            """;

    @Test
    void fullSignupFlowCreatesViewerAccount() throws Exception {
        String email = "new.user@example.test";
        String username = "new_user";
        String password = "NewPass123!";

        String sendResponse = graphQl(SEND_CODE, Map.of("input", Map.of("email", email)), null);
        assertNoErrors(sendResponse);

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendRegistrationCode(eq(email), codeCaptor.capture());
        String code = codeCaptor.getValue();

        String verifyResponse = graphQl(
                VERIFY_CODE,
                Map.of("input", Map.of("email", email, "code", code)),
                null
        );
        assertNoErrors(verifyResponse);
        String verificationToken = JsonPath.read(
                verifyResponse,
                "$.data.verifyRegistrationCode"
        );

        String registerResponse = graphQl(
                REGISTER,
                Map.of("input", Map.of(
                        "username", username,
                        "email", email,
                        "password", password,
                        "verificationToken", verificationToken
                )),
                null
        );
        assertNoErrors(registerResponse);
        assertEquals("viewer", JsonPath.read(registerResponse, "$.data.register.user.role"));
        assertEquals(
                "viewer",
                jdbcTemplate.queryForObject(
                        "SELECT role FROM users WHERE email = ?",
                        String.class,
                        email
                )
        );

        String loginResponse = login(username, password);
        assertNoErrors(loginResponse);
        String accessToken = JsonPath.read(loginResponse, "$.data.login.accessToken");

        String meResponse = graphQl(ME_QUERY, null, accessToken);
        assertNoErrors(meResponse);
        assertEquals(username, JsonPath.read(meResponse, "$.data.me.username"));
        assertEquals("viewer", JsonPath.read(meResponse, "$.data.me.role"));
    }

    @Test
    void registrationVerificationIgnoresRecoveryPurposeCodes() throws Exception {
        String email = "recovery.only@example.test";
        insertCode(email, "123456", "password_recovery");

        String response = graphQl(
                VERIFY_CODE,
                Map.of("input", Map.of("email", email, "code", "123456")),
                null
        );

        assertErrorContains(response, "verification code is invalid");
    }

    @Test
    void passwordResetIgnoresRegistrationPurposeCodes() throws Exception {
        insertCode(
                PostgresTestDatabase.SEED_EMAIL,
                "654321",
                "registration"
        );

        String response = graphQl(
                RESET_PASSWORD,
                Map.of("input", Map.of(
                        "usernameOrEmail", PostgresTestDatabase.SEED_USERNAME,
                        "code", "654321",
                        "password", "ChangedPass123!"
                )),
                null
        );

        assertErrorContains(response, "Invalid or expired recovery code");
    }

    private void insertCode(String email, String code, String purpose) {
        jdbcTemplate.update(
                """
                INSERT INTO email_verification_codes
                    (id, email, code_hash, issued_at, expires_at, attempts, purpose)
                VALUES (?, ?, ?, now(), now() + interval '10 minutes', 0, ?)
                """,
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(code),
                purpose
        );
    }
}
