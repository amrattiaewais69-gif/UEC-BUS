package edu.uec.utms.identity;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.DirectoryDtos;
import edu.uec.utms.directory.DirectoryService;
import edu.uec.utms.notify.EmailService;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.JwtService;
import edu.uec.utms.security.RefreshTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Authentication flows: login (with lockout), refresh rotation, logout,
 * password reset — SECURITY.md §2.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Valid encoded password used to equalize timing for unknown emails. */
    private String dummyHash;

    private final UserRepository userRepository;
    private final PasswordResetRepository passwordResetRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final EmailService emailService;
    private final AppProperties props;
    private final String frontendUrl;
    private final TransactionTemplate newTransaction;
    private final UserService userService;
    private final DirectoryService directoryService;
    private final PasswordPolicy passwordPolicy;

    public AuthService(UserRepository userRepository,
                       PasswordResetRepository passwordResetRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       AuditService auditService,
                       EmailService emailService,
                       AppProperties props,
                       PlatformTransactionManager transactionManager,
                       UserService userService,
                       DirectoryService directoryService,
                       PasswordPolicy passwordPolicy,
                       @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.userRepository = userRepository;
        this.passwordResetRepository = passwordResetRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.emailService = emailService;
        this.props = props;
        this.frontendUrl = frontendUrl;
        // failure counters must survive the rollback of a rejected login
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehaviorName("PROPAGATION_REQUIRES_NEW");
        this.userService = userService;
        this.directoryService = directoryService;
        this.passwordPolicy = passwordPolicy;
    }

    @jakarta.annotation.PostConstruct
    void init() {
        this.dummyHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    // ------------------------------------------------------------------ login
    @Transactional
    public AuthDtos.LoginResult login(AuthDtos.LoginRequest request, String ip, String ua) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findWithRolesByEmail(email).orElse(null);

        if (user == null) {
            // constant-ish work to reduce user enumeration by timing
            passwordEncoder.matches(request.password(), dummyHash);
            auditService.record(AuditAction.LOGIN_FAILED, "User", null,
                    null, MapOf.email(email));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
        }

        Instant now = Instant.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            long seconds = Duration.between(now, user.getLockedUntil()).toSeconds();
            long minutes = Math.max(1, (seconds + 59) / 60);
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED,
                    "Account temporarily locked due to repeated failed attempts. Try again in "
                            + minutes + " minute(s).");
        }
        if (!user.isUsable()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account is disabled.");
        }

        boolean matches = user.getPasswordHash() != null
                && passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (!matches) {
            registerFailure(user, email);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
        }

        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        CurrentUser principal = toPrincipal(user);
        String access = jwtService.issueAccessToken(principal);
        RefreshTokenService.IssuedToken refresh = refreshTokenService.issue(user.getId(), null, ip, ua);
        auditService.record(AuditAction.LOGIN, "User", user.getId().toString());
        AuthDtos.AuthResponse response = new AuthDtos.AuthResponse(access,
                jwtService.getAccessExpirationMs() / 1000, AuthDtos.UserDto.of(principal));
        return new AuthDtos.LoginResult(response, refresh.rawValue());
    }

    /**
     * Persists one failed attempt (and the resulting lock) in its own
     * transaction: the login transaction is about to roll back with the 401,
     * and the attempt counter must survive that or lockout never triggers.
     */
    private void registerFailure(User user, String email) {
        newTransaction.executeWithoutResult(status -> {
            User u = userRepository.findById(user.getId()).orElseThrow();
            int attempts = u.getFailedAttempts() + 1;
            u.setFailedAttempts(attempts);
            int max = props.getSecurity().getLoginMaxAttempts();
            if (attempts >= max) {
                long over = attempts - max;
                long seconds = Math.min(
                        props.getSecurity().getLoginLockBaseSeconds() * (1L << Math.min(over, 10)),
                        props.getSecurity().getLoginLockMaxSeconds());
                u.setLockedUntil(Instant.now().plusSeconds(seconds));
            }
            userRepository.save(u);
            auditService.record(AuditAction.LOGIN_FAILED, "User", u.getId().toString(),
                    null, MapOf.of("email", email, "attempts", attempts));
            log.info("Login failure for {} (attempt {})", email, attempts);
        });
    }

    // ------------------------------------------------------------ register
    /**
     * Public student self-registration: creates the login account (STUDENT
     * only) plus the directory profile atomically, then signs the student in.
     * University email domain + password policy + uniqueness are enforced by
     * the delegated services; 10 registrations/hour per IP at the filter.
     */
    @Transactional
    public AuthDtos.LoginResult register(AuthDtos.RegisterRequest request, String ip, String ua) {
        UserDtos.UserSummary created = userService.create(new UserDtos.CreateUserRequest(
                request.email(), request.fullName(), request.password(), List.of("STUDENT")));
        directoryService.createStudent(new DirectoryDtos.StudentRequest(
                request.studentNumber(), request.fullName(), request.facultyId(),
                request.mobile(), request.email(), true, created.id()));
        return login(new AuthDtos.LoginRequest(request.email(), request.password()), ip, ua);
    }

    // --------------------------------------------------------------- refresh
    @Transactional
    public AuthDtos.RefreshResult refresh(String rawToken, String ip, String ua) {
        RefreshTokenService.IssuedToken rotated = refreshTokenService.rotate(rawToken, ip, ua);
        User user = userRepository.findWithRolesById(rotated.entity().getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Session expired."));
        if (!user.isUsable()) {
            refreshTokenService.revokeFamily(rotated.entity().getFamilyId());
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account is disabled.");
        }
        auditService.record(AuditAction.TOKEN_REFRESH, "User", user.getId().toString());
        String access = jwtService.issueAccessToken(toPrincipal(user));
        return new AuthDtos.RefreshResult(
                new AuthDtos.RefreshResponse(access, jwtService.getAccessExpirationMs() / 1000),
                rotated.rawValue());
    }

    // ---------------------------------------------------------------- logout
    @Transactional
    public void logout(String rawToken) {
        if (rawToken != null && !rawToken.isBlank()) {
            var token = refreshTokenService.findByRaw(rawToken);
            if (token != null) {
                refreshTokenService.revokeFamily(token.getFamilyId());
                auditService.record(AuditAction.LOGOUT, "User", token.getUserId().toString());
            }
        }
    }

    public AuthDtos.UserDto me() {
        return AuthDtos.UserDto.of(CurrentUser.require());
    }

    // ------------------------------------------------------- password reset
    @Transactional
    public void requestPasswordReset(String email) {
        userRepository.findByEmail(email.trim().toLowerCase()).ifPresent(user -> {
            if (!user.isUsable() || user.getPasswordHash() == null) {
                return;
            }
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            PasswordReset reset = new PasswordReset();
            reset.setUserId(user.getId());
            reset.setTokenHash(sha256(raw));
            reset.setExpiresAt(Instant.now().plusSeconds(30 * 60));
            passwordResetRepository.save(reset);
            String link = frontendUrl + "/reset-password?token=" + raw;
            emailService.send(user.getEmail(), "Reset your UTMS password",
                    "<p>Hello " + user.getDisplayName()
                            + ",</p><p>Use this link within 30 minutes to reset your password: <a href=\""
                            + link + "\">Reset password</a></p><p>If you did not request this, ignore this email.</p>");
            auditService.record(AuditAction.PASSWORD_RESET_REQUEST, "User", user.getId().toString());
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordReset reset = passwordResetRepository.findByTokenHash(sha256(token))
                .filter(r -> r.getUsedAt() == null && r.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_CREDENTIALS,
                        "Reset link is invalid or expired."));
        reset.setUsedAt(Instant.now());
        passwordResetRepository.save(reset);
        User user = userRepository.findById(reset.getUserId())
                .orElseThrow(() -> ApiException.notFound("User"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
        auditService.record(AuditAction.PASSWORD_RESET, "User", user.getId().toString());
    }

    @Transactional
    public void changePassword(java.util.UUID userId, String currentPassword, String newPassword) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_CREDENTIALS,
                        "Current password is incorrect."));
        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS,
                    "Current password is incorrect.");
        }
        passwordPolicy.validate(newPassword, "newPassword");
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        // all other sessions die: the caller re-authenticates with the new secret
        refreshTokenService.revokeAllForUser(user.getId());
        auditService.record(AuditAction.PASSWORD_CHANGE, "User", user.getId().toString());
    }

    // -------------------------------------------------------------- helpers
    public static CurrentUser toPrincipal(User user) {
        Set<String> roles = user.getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet());
        Set<String> permissions = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getCode)
                .collect(java.util.stream.Collectors.toSet());
        return new CurrentUser(user.getId(), user.getEmail(), user.getDisplayName(), roles, permissions);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Tiny map helper for audit payloads. */
    static final class MapOf {
        private MapOf() {}
        static java.util.Map<String, Object> email(String email) {
            return of("email", email);
        }
        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                map.put(String.valueOf(kv[i]), kv[i + 1]);
            }
            return map;
        }
    }
}
