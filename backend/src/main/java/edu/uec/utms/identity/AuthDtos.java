package edu.uec.utms.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Request/response DTOs for authentication (API.md §2). */
public final class AuthDtos {

    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {}

    /**
     * Public student self-registration. Deliberately contains NO roles field:
     * every registrant becomes STUDENT, nothing else — privilege escalation by
     * construction is impossible.
     */
    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @NotBlank @Size(max = 255) String fullName,
            @NotBlank @Size(max = 32) String studentNumber,
            @NotNull java.util.UUID facultyId,
            @Size(max = 32) String mobile) {}

    public record UserDto(
            java.util.UUID id,
            String email,
            String displayName,
            List<String> roles,
            List<String> permissions) {

        public static UserDto of(edu.uec.utms.security.CurrentUser user) {
            return new UserDto(user.id(), user.email(), user.displayName(),
                    List.copyOf(user.roles()), List.copyOf(user.permissions()));
        }
    }

    public record AuthResponse(
            String accessToken,
            long expiresInSeconds,
            UserDto user) {}

    public record RefreshResponse(
            String accessToken,
            long expiresInSeconds) {}

    /** Refresh flow result: access token + the rotated raw refresh cookie value. */
    public record RefreshResult(RefreshResponse response, String rawRefreshToken) {}

    /** Login result: response body + the raw refresh token for the HttpOnly cookie. */
    public record LoginResult(AuthResponse response, String rawRefreshToken) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email String email) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 10, max = 128) String newPassword) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 10, max = 128) String newPassword) {}
}
