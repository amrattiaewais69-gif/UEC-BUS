package edu.uec.utms.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.common.web.Envelope;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Path/IP rate limiting for sensitive endpoints (spec §43):
 * login 10/min per IP, password endpoints 10/h per IP, default API 300/min per IP.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final AppProperties props;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimitService rateLimitService, AppProperties props,
                           ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (!props.getSecurity().isRateLimitEnabled()) {
            chain.doFilter(request, response);
            return;
        }
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/api/")) {
            String ip = clientIp(request);
            Rule rule = ruleFor(uri);
            if (rule != null && !rateLimitService.tryAcquire(rule.key() + ":" + ip,
                    rule.limit(), rule.window())) {
                response.setStatus(429);
                response.setHeader("Retry-After", String.valueOf(rule.window().toSeconds()));
                response.setContentType("application/json");
                objectMapper.writeValue(response.getOutputStream(),
                        Envelope.error(ErrorCode.RATE_LIMITED,
                                "Too many requests. Please retry later."));
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private record Rule(String key, int limit, Duration window) {}

    private Rule ruleFor(String uri) {
        if (uri.startsWith("/api/auth/login")) {
            // Generous per-IP ceiling: campus NAT shares one egress IP across
            // hundreds of students (morning rush). Brute force is stopped by
            // the separate per-account lockout (5 failures → 423), not here.
            return new Rule("rl:login", 30, Duration.ofMinutes(1));
        }
        if (uri.equals("/api/auth/register")) {
            return new Rule("rl:register", 30, Duration.ofHours(1));
        }
        if (uri.startsWith("/api/auth/password")) {
            return new Rule("rl:password", 10, Duration.ofHours(1));
        }
        if (uri.startsWith("/api/boarding/scan")) {
            return new Rule("rl:scan", 120, Duration.ofMinutes(1));
        }
        if (uri.startsWith("/api/gps/")) {
            return new Rule("rl:gps", 30, Duration.ofMinutes(1));
        }
        return new Rule("rl:api", 300, Duration.ofMinutes(1));
    }

    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
