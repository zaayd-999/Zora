package com.zora.zora.auth.service;

import com.zora.zora.auth.cookie.CookieService;
import com.zora.zora.auth.dto.AuthPayload;
import com.zora.zora.auth.dto.ChangePasswordInput;
import com.zora.zora.auth.dto.CreatedSession;
import com.zora.zora.auth.dto.LoginInput;
import com.zora.zora.auth.dto.PasswordRecoveryInput;
import com.zora.zora.auth.dto.RegisterInput;
import com.zora.zora.auth.dto.ResetPasswordInput;
import com.zora.zora.auth.dto.UserResponse;
import com.zora.zora.auth.dto.VerifyResetCodeInput;
import com.zora.zora.auth.mapper.UserMapper;
import com.zora.zora.auth.model.User;
import com.zora.zora.auth.model.UserVerificationCode;
import com.zora.zora.auth.model.VerificationCodeType;
import com.zora.zora.auth.repository.UserRepository;
import com.zora.zora.auth.repository.UserVerificationCodeRepository;
import com.zora.zora.auth.security.SecurityUtilityService;
import com.zora.zora.common.api.ApiResponse;
import com.zora.zora.common.api.ApiResponseInfo;
import com.zora.zora.common.error.ApiException;
import com.zora.zora.service.MailService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;


@Service
public class AuthService {

    private static final Duration RECOVERY_LIFETIME = Duration.ofMinutes(15);
    private static final String RESET_COOKIE = "password_reset";
    private static final String CREATED_SESSION_ATTRIBUTE = AuthService.class.getName() + ".createdSession";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MailService mailService;
    private final UserMapper userMapper = UserMapper.getInstance();
    private final CookieService cookieService = CookieService.getInstance();
    private final UserSessionService userSessionService;
    private final SignupVerificationService signupVerificationService;

    private final UserVerificationCodeRepository verificationCodeRepository;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
            UserSessionService userSessionService, UserVerificationCodeRepository verificationCodeRepository,
            JdbcAggregateTemplate jdbcAggregateTemplate, MailService mailService,
            SignupVerificationService signupVerificationService) {
        this.verificationCodeRepository = verificationCodeRepository;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userSessionService = userSessionService;
        this.mailService = mailService;
        this.signupVerificationService = signupVerificationService;
    }

    @Transactional
    public ApiResponse<AuthPayload> register(RegisterInput input) {
        String username = input.username().trim();
        String email = input.email().trim().toLowerCase(Locale.ROOT);

        signupVerificationService.validateRegistrationToken(email, input.verificationToken());

        if(userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username is already in use");
        }

        if((userRepository.existsByEmail(email))) {
            throw new IllegalArgumentException("Email is already in use");
        }

        Instant now = Instant.now();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(input.password()));
        user.setRole("viewer");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user = jdbcAggregateTemplate.insert(user);

        mailService.sendWelcomeMessage(user.getEmail(), user.getUsername());

        return new ApiResponse<>(
            issueSession(user, null, requestAttributes()),
            new ApiResponseInfo(
                "Register successful",
                "AUTH_REGISTER_SUCCESS"
            )
        );
    }

    public UserResponse me() {
        var request = requestAttributes().getRequest();
        return userSessionService.findActiveUserId(
                        parseCookieId(cookieService.readCookie(request, "session_id")),
                        parseCookieId(cookieService.readCookie(request, "device_id")),
                        cookieService.readCookie(request, "refresh_token"))
                .flatMap(userRepository::findById)
                .map(userMapper::toResponse)
                .orElseThrow(this::loginRequired);
    }

    public ApiResponse<AuthPayload> refreshToken() {
        var request = requestAttributes().getRequest();
        UUID userId = userSessionService.findActiveUserId(
                        parseCookieId(cookieService.readCookie(request, "session_id")),
                        parseCookieId(cookieService.readCookie(request, "device_id")),
                        cookieService.readCookie(request, "refresh_token"))
                .orElseThrow(this::loginRequired);
        User user = userRepository.findById(userId).orElseThrow(this::loginRequired);
        AuthPayload payload = new AuthPayload(jwtService.generateAccessToken(user), userMapper.toResponse(user));
        return new ApiResponse<>(payload, new ApiResponseInfo("Session refreshed", "AUTH_REFRESH_SUCCESS"));
    }

    @Transactional
    public ApiResponse<AuthPayload> login(LoginInput input) {
        User user = findUser(input.usernameOrEmail())
                .flatMap(account -> userRepository.findByIdForUpdate(account.getId()))
                .orElseThrow(() -> new ApiException(
                        "Invalid credentials", "INVALID_CREDENTIALS", ErrorType.UNAUTHORIZED));

        if(!passwordEncoder.matches(input.password(), user.getPasswordHash())) {
            throw new ApiException(
                "Invalid credentials",
                "INVALID_CREDENTIALS",
                ErrorType.UNAUTHORIZED
            );
        }

        ServletRequestAttributes attributes = requestAttributes();
        String deviceCookie = cookieService.readCookie(attributes.getRequest(), "device_id");
        AuthPayload authPayload = issueSession(user, parseCookieId(deviceCookie), attributes);
        return new ApiResponse<>(authPayload, new ApiResponseInfo("Login successful", "AUTH_LOGIN_SUCCESS"));
    }

    private AuthPayload issueSession(User user, UUID deviceId, ServletRequestAttributes attributes) {
        CreatedSession session = userSessionService.createSession(user.getId(), deviceId);
        AuthPayload authPayload = new AuthPayload(jwtService.generateAccessToken(user), userMapper.toResponse(user));
        attributes.getRequest().setAttribute(CREATED_SESSION_ATTRIBUTE, session);

        HttpServletResponse response = attributes.getResponse();
        cookieService.writeCookie(response, "device_id", session.deviceId().toString(),
                Duration.ofDays(365), true);
        cookieService.writeCookie(response, "session_id", session.sessionId().toString(),
                UserSessionService.SESSION_LIFETIME, true);
        cookieService.writeCookie(response, "refresh_token", session.refreshToken(),
                UserSessionService.SESSION_LIFETIME, true);

        return authPayload;
    }

    private UUID parseCookieId(String deviceCookie) {
        if (deviceCookie == null || deviceCookie.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(deviceCookie);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Transactional
    public ApiResponse<Boolean> passwordRecovery(PasswordRecoveryInput input) {
        Optional<User> user = findUser(input.usernameOrEmail())
                .flatMap(account -> userRepository.findByIdForUpdate(account.getId()));
        if (user.isPresent()) {
            User account = user.get();
            Instant now = Instant.now();
            boolean cooldown = verificationCodeRepository.findLatestPasswordRecoveryCode(account.getId())
                    .filter(code -> code.getIssuedAt().plusSeconds(60).isAfter(now))
                    .isPresent();
            if (!cooldown) {
                String code = SecurityUtilityService.generateCode(12);
                UserVerificationCode recovery = new UserVerificationCode();
                recovery.setId(UUID.randomUUID());
                recovery.setUserId(account.getId());
                recovery.setVerificationCodeType(VerificationCodeType.PASSWORD_RECOVERY);
                recovery.setCodeHash(passwordEncoder.encode(code));
                recovery.setIssuedAt(now);
                recovery.setExpiresAt(now.plus(RECOVERY_LIFETIME));
                jdbcAggregateTemplate.insert(recovery);
                mailService.sendRecoveryCode(account.getEmail(), code);
            }
        }
        return success("If the account exists, a recovery code will be sent", "PASSWORD_RECOVERY_SUCCESS");
    }

    @Transactional
    public ApiResponse<Boolean> verifyResetCode(VerifyResetCodeInput input) {
        ServletRequestAttributes attributes = requestAttributes();
        User user = lockRecoveryUser(input.usernameOrEmail());
        Instant now = Instant.now();
        UserVerificationCode recovery = activeRecoveryCode(user, now);

        if (recovery.getVerifiedAt() != null || !passwordEncoder.matches(input.code(), recovery.getCodeHash())) {
            throw invalidRecovery();
        }

        String resetToken = SecurityUtilityService.generateRefreshToken();
        recovery.setCodeHash(passwordEncoder.encode(resetToken));
        recovery.setVerifiedAt(now);
        verificationCodeRepository.save(recovery);
        cookieService.writeCookie(attributes.getResponse(), RESET_COOKIE, resetToken,
                Duration.between(now, recovery.getExpiresAt()), true);
        return success("Recovery code verified", "VERIFY_CODE_SUCCESS");
    }

    @Transactional
    public ApiResponse<Boolean> resetPassword(ResetPasswordInput input) {
        ServletRequestAttributes attributes = requestAttributes();
        String resetToken = cookieService.readCookie(attributes.getRequest(), RESET_COOKIE);
        if (resetToken == null || resetToken.length() != 43) {
            throw invalidRecovery();
        }
        validatePasswordLength(input.password());

        User user = lockRecoveryUser(input.usernameOrEmail());
        Instant now = Instant.now();
        UserVerificationCode recovery = activeRecoveryCode(user, now);
        if (recovery.getVerifiedAt() == null || !matchesResetToken(resetToken, recovery.getCodeHash())) {
            throw invalidRecovery();
        }

        user.setPasswordHash(passwordEncoder.encode(input.password()));
        user.setUpdatedAt(now);
        userRepository.save(user);
        recovery.setUsedAt(now);
        verificationCodeRepository.save(recovery);
        userSessionService.revokeSessionsForUser(user.getId(), now);
        cookieService.deleteCookie(attributes.getResponse(), RESET_COOKIE, true);
        return success("Password reset successfully", "PASSWORD_RESET_SUCCESS");
    }

    public ApiResponse<Boolean> logout() {
        ServletRequestAttributes attributes = requestAttributes();
        var request = attributes.getRequest();
        CreatedSession session = (CreatedSession) request.getAttribute(CREATED_SESSION_ATTRIBUTE);
        boolean revoked;
        if (session == null) {
            revoked = userSessionService.revokeSession(parseCookieId(cookieService.readCookie(request, "session_id")),
                    parseCookieId(cookieService.readCookie(request, "device_id")),
                    cookieService.readCookie(request, "refresh_token"));
        } else {
            revoked = userSessionService.revokeSession(session.sessionId(), session.deviceId(), session.refreshToken());
            request.removeAttribute(CREATED_SESSION_ATTRIBUTE);
        }
        if (!revoked) {
            throw new ApiException("Login required", "UNAUTHENTICATED", ErrorType.UNAUTHORIZED);
        }
        cookieService.deleteCookie(attributes.getResponse(), "session_id", true);
        cookieService.deleteCookie(attributes.getResponse(), "refresh_token", true);
        return success("Logout successful", "AUTH_LOGOUT_SUCCESS");
    }

    @Transactional
    public ApiResponse<AuthPayload> changePassword(ChangePasswordInput input) {
        ServletRequestAttributes attributes = requestAttributes();
        var request = attributes.getRequest();
        CreatedSession session = (CreatedSession) request.getAttribute(CREATED_SESSION_ATTRIBUTE);
        UUID sessionId = session == null
                ? parseCookieId(cookieService.readCookie(request, "session_id")) : session.sessionId();
        UUID deviceId = session == null
                ? parseCookieId(cookieService.readCookie(request, "device_id")) : session.deviceId();
        String refreshToken = session == null
                ? cookieService.readCookie(request, "refresh_token") : session.refreshToken();
        UUID userId = userSessionService.findActiveUserId(sessionId, deviceId, refreshToken)
                .orElseThrow(this::loginRequired);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(this::loginRequired);

        if (!passwordEncoder.matches(input.currentPassword(), user.getPasswordHash())) {
            throw new ApiException("Current password is incorrect", "INVALID_CREDENTIALS", ErrorType.UNAUTHORIZED);
        }
        validatePasswordLength(input.newPassword());
        if (!userSessionService.revokeSession(sessionId, deviceId, refreshToken)) {
            throw loginRequired();
        }
        user.setPasswordHash(passwordEncoder.encode(input.newPassword()));
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
        AuthPayload authPayload = issueSession(user, deviceId, attributes);
        return new ApiResponse<>(authPayload, new ApiResponseInfo("Password changed successfully", "PASSWORD_CHANGE_SUCCESS"));
    }

    private ApiException loginRequired() {
        return new ApiException("Login required", "UNAUTHENTICATED", ErrorType.UNAUTHORIZED);
    }

    private void validatePasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException("Password must be at most 72 UTF-8 bytes", "INVALID_PASSWORD", ErrorType.BAD_REQUEST);
        }
    }

    private Optional<User> findUser(String usernameOrEmail) {
        String identifier = usernameOrEmail.trim();
        return userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier.toLowerCase(Locale.ROOT)));
    }

    private User lockRecoveryUser(String identifier) {
        return findUser(identifier)
                .flatMap(user -> userRepository.findByIdForUpdate(user.getId()))
                .orElseThrow(this::invalidRecovery);
    }

    private UserVerificationCode activeRecoveryCode(User user, Instant now) {
        return verificationCodeRepository.findLatestPasswordRecoveryCode(user.getId())
                .filter(code -> code.getUsedAt() == null && code.getExpiresAt().isAfter(now))
                .orElseThrow(this::invalidRecovery);
    }

    private ApiException invalidRecovery() {
        return new ApiException("Invalid or expired password recovery credential",
                "INVALID_OR_EXPIRED_CODE", ErrorType.BAD_REQUEST);
    }

    private boolean matchesResetToken(String resetToken, String codeHash) {
        if (codeHash != null && codeHash.startsWith("$sha256$")) {
            return SecurityUtilityService.verifyHash(resetToken, codeHash);
        }
        return passwordEncoder.matches(resetToken, codeHash);
    }

    private ApiResponse<Boolean> success(String message, String code) {
        return new ApiResponse<>(true, new ApiResponseInfo(message, code));
    }

    private ServletRequestAttributes requestAttributes() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                && attributes.getResponse() != null) {
            return attributes;
        }
        throw new IllegalStateException("HTTP request context unavailable");
    }
}
