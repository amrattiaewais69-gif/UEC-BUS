package edu.uec.utms.security;

import edu.uec.utms.common.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Short-lived access tokens (HS256). Identity only — roles/permissions are
 * re-read from the DB by the filter on every request.
 */
@Service
public class JwtService {

    private final AppProperties props;
    private SecretKey key;

    public JwtService(AppProperties props) {
        this.props = props;
    }

    @PostConstruct
    void validateSecret() {
        byte[] secret = props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 characters. Set the JWT_SECRET environment variable.");
        }
        this.key = Keys.hmacShaKeyFor(secret);
    }

    public String issueAccessToken(CurrentUser user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(props.getJwt().getAccessExpirationMs());
        return Jwts.builder()
                .issuer(props.getJwt().getIssuer())
                .subject(user.id().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public long getAccessExpirationMs() {
        return props.getJwt().getAccessExpirationMs();
    }

    /**
     * Parses and verifies a token.
     *
     * @return userId (subject)
     * @throws JwtException on invalid/expired/tampered tokens
     */
    public UUID parseUserId(String token) throws JwtException {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(props.getJwt().getIssuer())
                .clockSkewSeconds(60)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return UUID.fromString(claims.getSubject());
    }
}
