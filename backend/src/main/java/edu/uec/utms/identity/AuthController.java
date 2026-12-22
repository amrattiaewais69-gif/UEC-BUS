package edu.uec.utms.identity;

import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.RateLimitFilter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Auth endpoints (API.md §2). Refresh/logout require the X-Requested-With
 * header as a CSRF defense for the cookie-based refresh flow.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String CSRF_HEADER = "X-Requested-With";
    private static final String CSRF_VALUE = "XMLHttpRequest";

    private final AuthService authService;
    private final edu.uec.utms.common.config.AppProperties props;

    public AuthController(AuthService authService, edu.uec.utms.common.config.AppProperties props) {
        this.authService = authService;
        this.props = props;
    }

    @PostMapping("/login")
    public ResponseEntity<Envelope<AuthDtos.AuthResponse>> login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletRequest http,
            HttpServletResponse response) {
        var result = authService.login(request, RateLimitFilter.clientIp(http),
                userAgent(http));
        addRefreshCookie(response, result.rawRefreshToken());
        return ResponseEntity.ok(Envelope.ok(result.response()));
    }

    @PostMapping("/register")
    public ResponseEntity<Envelope<AuthDtos.AuthResponse>> register(
            @Valid @RequestBody AuthDtos.RegisterRequest request,
            HttpServletRequest http,
            HttpServletResponse response) {
        var result = authService.register(request, RateLimitFilter.clientIp(http),
                userAgent(http));
        addRefreshCookie(response, result.rawRefreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(Envelope.ok(result.response()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Envelope<AuthDtos.RefreshResponse>> refresh(
            @RequestHeader(value = CSRF_HEADER, required = false) String csrfHeader,
            @CookieValue(value = "${app.jwt.cookieName:utms_rt}", required = false) String cookie,
            HttpServletRequest http,
            HttpServletResponse response) {
        requireCsrfHeader(csrfHeader);
        var result = authService.refresh(cookie, RateLimitFilter.clientIp(http), userAgent(http));
        addRefreshCookie(response, result.rawRefreshToken());
        return ResponseEntity.ok(Envelope.ok(result.response()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = CSRF_HEADER, required = false) String csrfHeader,
            @CookieValue(value = "${app.jwt.cookieName:utms_rt}", required = false) String cookie,
            HttpServletResponse response) {
        requireCsrfHeader(csrfHeader);
        authService.logout(cookie);
        clearRefreshCookie(response);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<Envelope<AuthDtos.UserDto>> me() {
        return ResponseEntity.ok(Envelope.ok(authService.me()));
    }

    @PostMapping("/password/forgot")
    public ResponseEntity<Envelope<Void>> forgot(
            @Valid @RequestBody AuthDtos.ForgotPasswordRequest request) {
        authService.requestPasswordReset(request.email());
        // always 202 — no account enumeration
        return ResponseEntity.accepted().body(Envelope.ok());
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Envelope<Void>> reset(
            @Valid @RequestBody AuthDtos.ResetPasswordRequest request) {
        authService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(Envelope.ok());
    }

    @PostMapping("/password/change")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Envelope<Void>> change(
            @Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
        authService.changePassword(
                edu.uec.utms.security.CurrentUser.require().id(),
                request.currentPassword(), request.newPassword());
        return ResponseEntity.ok(Envelope.ok());
    }

    private void requireCsrfHeader(String header) {
        if (!CSRF_VALUE.equals(header)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Missing required header.");
        }
    }

    private void addRefreshCookie(HttpServletResponse response, String rawToken) {
        Cookie cookie = new Cookie(props.getJwt().getCookieName(), rawToken);
        cookie.setHttpOnly(true);
        cookie.setSecure(props.getJwt().isCookieSecure());
        cookie.setPath(props.getJwt().getCookiePath());
        cookie.setMaxAge((int) Duration.ofDays(props.getJwt().getRefreshExpirationDays()).getSeconds());
        cookie.setAttribute("SameSite", props.getJwt().getCookieSameSite());
        response.addCookie(cookie);
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(props.getJwt().getCookieName(), "");
        cookie.setHttpOnly(true);
        cookie.setSecure(props.getJwt().isCookieSecure());
        cookie.setPath(props.getJwt().getCookiePath());
        cookie.setMaxAge(0);
        cookie.setAttribute("SameSite", props.getJwt().getCookieSameSite());
        response.addCookie(cookie);
    }

    private String userAgent(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        return ua == null ? null : (ua.length() > 512 ? ua.substring(0, 512) : ua);
    }
}
