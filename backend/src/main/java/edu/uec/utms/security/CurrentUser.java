package edu.uec.utms.security;

import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.UUID;

/**
 * Authenticated principal built from the DATABASE on every request
 * (permissions are never trusted from the token — SECURITY.md §3).
 */
public record CurrentUser(UUID id, String email, String displayName,
                          Set<String> roles, Set<String> permissions) {

    public boolean has(String permission) {
        return permissions.contains(permission);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public static CurrentUser safeGet() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return user;
        }
        return null;
    }

    public static CurrentUser require() {
        CurrentUser user = safeGet();
        if (user == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication required.");
        }
        return user;
    }
}
