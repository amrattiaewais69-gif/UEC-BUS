package edu.uec.utms.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** User management DTOs (API.md §3). */
public final class UserDtos {

    private UserDtos() {}

    public record CreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 128) String displayName,
            @NotBlank @Size(min = 10, max = 128) String password,
            @NotEmpty List<String> roles) {}

    public record UpdateUserRequest(
            @Size(max = 128) String displayName,
            @Size(min = 10, max = 128) String password,
            List<String> roles,
            Boolean enabled) {}

    public record UserSummary(
            UUID id,
            String email,
            String displayName,
            List<String> roles,
            boolean enabled,
            boolean active,
            java.time.Instant createdAt) {}

    public record RoleDto(UUID id, String name, String description) {}

    public record PermissionDto(String code, String description) {}
}
