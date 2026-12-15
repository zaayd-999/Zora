package com.zora.zora.auth.service;

import com.zora.zora.auth.repository.UserRepository;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SignupVerificationServiceTests {
    private final com.zora.zora.service.JwtService tokens = mock(com.zora.zora.service.JwtService.class);
    private final SignupVerificationService service = new SignupVerificationService(
            mock(UserRepository.class), mock(RegistrationVerificationCodeRepository.class),
            mock(JdbcAggregateTemplate.class), mock(PasswordEncoder.class), tokens,
            mock(com.zora.zora.service.MailService.class));

    @Test
    void registrationTokenMustMatchTheEmailAndPurpose() {
        Claims claims = mock(Claims.class);
        when(tokens.parseToken("token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("email_verification");
        when(claims.get("email", String.class)).thenReturn("verified@example.test");
        when(claims.getSubject()).thenReturn("verified@example.test");

        assertDoesNotThrow(() -> service.validateRegistrationToken("verified@example.test", "token"));
        assertThrows(IllegalArgumentException.class,
                () -> service.validateRegistrationToken("other@example.test", "token"));

        when(claims.get("type", String.class)).thenReturn("access");
        assertThrows(IllegalArgumentException.class,
                () -> service.validateRegistrationToken("verified@example.test", "token"));
    }
}
