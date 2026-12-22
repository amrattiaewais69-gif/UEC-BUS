package edu.uec.utms.common.audit;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.security.Permissions;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Read-only audit trail (API.md §12): immutable, filterable, sortable. */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    /** Sort keys the UI may send, mapped to real entity properties. */
    private static final Map<String, String> SORT_ALIASES = Map.of(
            "timestamp", "createdAt",
            "userId", "actorUserId",
            "actorUserId", "actorUserId",
            "userEmail", "actorEmail",
            "actorEmail", "actorEmail",
            "entityType", "entityType",
            "action", "action",
            "entityId", "entityId",
            "createdAt", "createdAt",
            "id", "id");

    private static final int MAX_DETAILS = 500;

    private final AuditLogRepository auditLogRepository;

    public AuditController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public record AuditEntryView(Long id, UUID userId, String userEmail, String actor,
                                 String entityType, String entityId, String action,
                                 String details, Instant timestamp, Instant createdAt) {}

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.AUDIT_VIEW + "')")
    public ResponseEntity<Envelope<PageData<AuditEntryView>>> page(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                sanitizeSort(sort));
        Page<AuditEntryView> result = auditLogRepository
                .search(parseUuid(userId), trim(entityType), trim(action), from, to, pageable)
                .map(this::toView);
        return ResponseEntity.ok(Envelope.page(result));
    }

    private AuditEntryView toView(AuditLog log) {
        String raw = log.getNewValue() != null ? log.getNewValue() : log.getOldValue();
        String details = raw == null ? null
                : (raw.length() > MAX_DETAILS ? raw.substring(0, MAX_DETAILS) : raw);
        return new AuditEntryView(log.getId(), log.getActorUserId(), log.getActorEmail(),
                log.getActorRoles(), log.getEntityType(), log.getEntityId(), log.getAction(),
                details, log.getCreatedAt(), log.getCreatedAt());
    }

    private static Sort sanitizeSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",");
        String property = SORT_ALIASES.getOrDefault(parts[0].trim(), "createdAt");
        Sort.Direction direction = parts.length > 1
                && "asc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, property);
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST, "Invalid user id.");
        }
    }

    private static String trim(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
