package edu.uec.utms;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Login rate limiting (SECURITY.md §4): 30 attempts per minute per IP.
 *
 * <p>The ceiling is deliberately generous: campus NAT shares one egress IP
 * across hundreds of students (morning rush), and brute force is stopped by
 * the separate per-account lockout (5 failures → 423), not by this bucket.</p>
 * <p>The shared test context disables the limiter (the suites log in far more
 * often than production would), so this class runs in its own Spring context
 * with {@code app.security.rate-limit-enabled=true} re-enabled. Each test uses
 * its own {@code X-Forwarded-For} address, which is the limiter's key.</p>
 */
@TestPropertySource(properties = "app.security.rate-limit-enabled=true")
class RateLimitIntegrationTest extends AbstractIntegrationTest {

    @Test
    void loginAllowsThirtyAttemptsPerMinuteThenAnswers429() throws Exception {
        String ip = uniqueIp();

        // Nonexistent accounts: the per-IP budget must be consumed by failed
        // logins regardless of which account is targeted, and no real account
        // exists here to hit the separate 5-attempt lockout (SECURITY.md §4).
        for (int i = 0; i < 30; i++) {
            loginAttempt(ip, "nobody-" + i + "@utms.local", "wrong-password-" + i)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        loginAttempt(ip, "nobody-again@utms.local", "wrong-password-again")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void successfulLoginsConsumeTheSameBudget() throws Exception {
        String ip = uniqueIp();

        for (int i = 0; i < 30; i++) {
            loginAttempt(ip, "student1@utms.local", DEV_PASSWORD)
                    .andExpect(status().isOk());
        }

        loginAttempt(ip, "student1@utms.local", DEV_PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    private org.springframework.test.web.servlet.ResultActions loginAttempt(
            String ip, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .header("X-Forwarded-For", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", password))));
    }

    /** Documentation-range address, unique per call so buckets never collide. */
    private String uniqueIp() {
        return "198.51.100." + IP_SEQUENCE.getAndIncrement();
    }

    private static final java.util.concurrent.atomic.AtomicInteger IP_SEQUENCE =
            new java.util.concurrent.atomic.AtomicInteger(1);
}
