package edu.uec.utms.identity;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.config.AppProperties;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.CurrentUserProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * User account management + principal loading for the security layer.
 */
@Service
public class UserService implements CurrentUserProvider {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuditService auditService;
    private final AppProperties props;

    public UserService(UserRepository userRepository, RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
                       AuditService auditService, AppProperties props) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.auditService = auditService;
        this.props = props;
    }

    // ------------------------------------------------- CurrentUserProvider
    @Override
    public CurrentUser load(UUID userId) {
        return userRepository.findWithRolesById(userId)
                .filter(User::isUsable)
                .map(AuthService::toPrincipal)
                .orElse(null);
    }

    // ----------------------------------------------------------------- CRUD
    @Transactional
    public UserDtos.UserSummary create(UserDtos.CreateUserRequest request) {
        String email = request.email().trim().toLowerCase();
        validateEmailDomain(email);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "A user with this email already exists.");
        }
        passwordPolicy.validate(request.password(), "password");

        User user = new User();
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEnabled(true);
        user.setActive(true);
        user.setRoles(resolveRoles(request.roles()));
        User saved = userRepository.save(user);
        auditService.record(AuditAction.USER_CREATE, "User", saved.getId(),
                null, MapSnap.of("email", email, "roles", request.roles()));
        return toSummary(saved);
    }

    @Transactional
    public UserDtos.UserSummary update(UUID id, UserDtos.UpdateUserRequest request) {
        User user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (request.displayName() != null && !request.displayName().isBlank()) {
            user.setDisplayName(request.displayName().trim());
        }
        if (request.password() != null && !request.password().isBlank()) {
            passwordPolicy.validate(request.password(), "password");
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        if (request.roles() != null) {
            user.setRoles(resolveRoles(request.roles()));
        }
        if (request.enabled() != null) {
            user.setEnabled(request.enabled());
        }
        User saved = userRepository.save(user);
        auditService.record(AuditAction.USER_UPDATE, "User", id, null,
                MapSnap.of("displayName", saved.getDisplayName(), "enabled", saved.isEnabled(),
                        "roles", request.roles()));
        if (Boolean.FALSE.equals(request.enabled())) {
            auditService.record(AuditAction.ROLE_CHANGE, "User", id, null, "disabled");
        }
        return toSummary(saved);
    }

    @Transactional
    public void deactivate(UUID id, CurrentUser actor) {
        if (actor.id().equals(id)) {
            throw new ApiException(ErrorCode.CONFLICT, "You cannot deactivate your own account.");
        }
        User user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        user.setActive(false);
        user.setEnabled(false);
        userRepository.save(user);
        auditService.record(AuditAction.USER_DEACTIVATE, "User", id);
    }

    @Transactional(readOnly = true)
    public Page<UserDtos.UserSummary> list(String q, Pageable pageable) {
        String needle = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
        return userRepository.search(needle, pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public UserDtos.UserSummary get(UUID id) {
        return toSummary(userRepository.findById(id).orElseThrow(() -> ApiException.notFound("User")));
    }

    @Transactional(readOnly = true)
    public List<UserDtos.RoleDto> roles() {
        return roleRepository.findAll().stream()
                .map(r -> new UserDtos.RoleDto(r.getId(), r.getName(), r.getDescription()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserDtos.PermissionDto> permissions() {
        return edu.uec.utms.security.Permissions.ALL.length > 0
                ? java.util.Arrays.stream(edu.uec.utms.security.Permissions.ALL)
                        .map(c -> new UserDtos.PermissionDto(c, null)).toList()
                : List.of();
    }

    // -------------------------------------------------------------- helpers
    private Set<Role> resolveRoles(List<String> roleNames) {
        if (roleNames == null || roleNames.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "At least one role is required.");
        }
        Set<Role> roles = new HashSet<>();
        for (String name : roleNames) {
            Role role = roleRepository.findByName(name)
                    .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED,
                            "Unknown role: " + name));
            roles.add(role);
        }
        return roles;
    }

    private void validateEmailDomain(String email) {
        if (!props.getUniversity().isStrictEmailDomain()) {
            return;
        }
        int at = email.lastIndexOf('@');
        String domain = at < 0 ? "" : email.substring(at + 1);
        boolean allowed = props.getUniversity().getAllowedEmailDomains().stream()
                .anyMatch(d -> d.equalsIgnoreCase(domain));
        if (!allowed) {
            throw new ApiException(ErrorCode.EMAIL_DOMAIN_INVALID,
                    "Email must belong to an allowed university domain.");
        }
    }

    private UserDtos.UserSummary toSummary(User user) {
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        return new UserDtos.UserSummary(user.getId(), user.getEmail(), user.getDisplayName(),
                roles, user.isEnabled(), user.isActive(), user.getCreatedAt());
    }

    /** Small map payload helper for audit snapshots. */
    static final class MapSnap {
        private MapSnap() {}

        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (kv[i + 1] != null) {
                    map.put(String.valueOf(kv[i]), kv[i + 1]);
                }
            }
            return map;
        }
    }
}
