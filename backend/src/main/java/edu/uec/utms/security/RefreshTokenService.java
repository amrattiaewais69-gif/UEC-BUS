package edu.uec.utms.security;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh token lifecycle: opaque 256-bit values, stored as SHA-256 hashes,
 * rotated on every refresh; replay of a rotated (revoked) token revokes the
 * whole family (theft detection) — SECURITY.md §2.
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final AppProperties props;
    private final AuditService auditService;

    public RefreshTokenService(RefreshTokenRepository repository, AppProperties props,
                               AuditService auditService) {
        this.repository = repository;
        this.props = props;
        this.auditService = auditService;
    }

    public record IssuedToken(String rawValue, RefreshToken entity) {}

    public IssuedToken issue(UUID userId, UUID familyId, String ip, String ua) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setTokenHash(sha256(raw));
        token.setFamilyId(familyId == null ? UUID.randomUUID() : familyId);
        token.setExpiresAt(Instant.now().plusSeconds(
                props.getJwt().getRefreshExpirationDays() * 24 * 3600));
        token.setCreatedIp(ip);
        token.setUserAgent(ua);
        repository.save(token);
        return new IssuedToken(raw, token);
    }

    /**
     * Rotates the presented token. Throws UNAUTHENTICATED on missing/expired;
     * revokes the whole family on reuse of a revoked token.
     */
    @Transactional
    public IssuedToken rotate(String rawToken, String ip, String ua) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Session expired. Please sign in again.");
        }
        RefreshToken token = repository.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED,
                        "Session expired. Please sign in again."));

        if (token.getRevokedAt() != null) {
            // reuse of a rotated token -> assume theft, kill the family
            repository.revokeFamily(token.getFamilyId(), Instant.now());
            auditService.record(AuditAction.TOKEN_REUSE_DETECTED, "RefreshToken",
                    token.getFamilyId().toString(), null, null);
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Session revoked. Please sign in again.");
        }
        if (token.getExpiresAt().isBefore(Instant.now())) {
            repository.revokeFamily(token.getFamilyId(), Instant.now());
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Session expired. Please sign in again.");
        }

        token.setRevokedAt(Instant.now());
        repository.save(token);
        return issue(token.getUserId(), token.getFamilyId(), ip, ua);
    }

    public void revokeFamily(UUID familyId) {
        repository.revokeFamily(familyId, Instant.now());
    }

    public void revokeAllForUser(UUID userId) {
        repository.revokeAllForUser(userId, Instant.now());
    }

    /** Raw token lookup for the filter/controller (cookie value). */
    public RefreshToken findByRaw(String raw) {
        return repository.findByTokenHash(sha256(raw)).orElse(null);
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
