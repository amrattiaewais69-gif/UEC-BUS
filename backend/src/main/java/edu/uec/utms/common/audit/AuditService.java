package edu.uec.utms.common.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uec.utms.common.web.TraceIds;
import edu.uec.utms.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Set;

/**
 * Writes audit records. Never throws into the business path — audit failures
 * are logged loudly instead of breaking transactions (audit of *critical*
 * actions is asserted by tests via the repository).
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "newPassword", "currentPassword", "token", "accessToken",
            "qrToken", "secret", "passwordHash", "tokenHash");

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void record(AuditAction action, String entityType, Object entityId) {
        record(action.name(), entityType, entityId, null, null);
    }

    public void record(AuditAction action, String entityType, Object entityId,
                       Object oldValue, Object newValue) {
        record(action.name(), entityType, entityId, oldValue, newValue);
    }

    public void record(String action, String entityType, Object entityId,
                       Object oldValue, Object newValue) {
        try {
            AuditLog entry = new AuditLog();
            CurrentUser user = CurrentUser.safeGet();
            if (user != null) {
                entry.setActorUserId(user.id());
                entry.setActorEmail(user.email());
                entry.setActorRoles(String.join(",", user.roles()));
            }
            entry.setAction(action);
            entry.setEntityType(entityType);
            entry.setEntityId(entityId == null ? null : String.valueOf(entityId));
            entry.setOldValue(toMaskedJson(oldValue));
            entry.setNewValue(toMaskedJson(newValue));
            enrichFromRequest(entry);
            repository.save(entry);
        } catch (Exception e) {
            log.error("AUDIT WRITE FAILED action={} entity={}{}", action, entityType,
                    entityId == null ? "" : " id=" + entityId, e);
        }
    }

    private void enrichFromRequest(AuditLog entry) {
        entry.setRequestId(TraceIds.current());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            String ip = (forwarded != null && !forwarded.isBlank())
                    ? forwarded.split(",")[0].trim()
                    : request.getRemoteAddr();
            entry.setIp(ip);
            String ua = request.getHeader("User-Agent");
            if (ua != null) {
                entry.setUserAgent(ua.length() > 512 ? ua.substring(0, 512) : ua);
            }
        }
    }

    /** Serializes state snapshots with sensitive keys masked (spec §55). */
    private String toMaskedJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s.length() > 4000 ? s.substring(0, 4000) : s;
        }
        try {
            @SuppressWarnings("unchecked")
            var node = objectMapper.convertValue(value, com.fasterxml.jackson.databind.JsonNode.class);
            mask(node);
            String json = objectMapper.writeValueAsString(node);
            return json.length() > 4000 ? json.substring(0, 4000) : json;
        } catch (JsonProcessingException | IllegalArgumentException e) {
            return "<unserializable>";
        }
    }

    private void mask(com.fasterxml.jackson.databind.JsonNode node) {
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                if (SENSITIVE_KEYS.contains(entry.getKey())) {
                    ((com.fasterxml.jackson.databind.node.ObjectNode) node)
                            .put(entry.getKey(), "***");
                } else {
                    mask(entry.getValue());
                }
            }
        } else if (node.isArray()) {
            node.forEach(this::mask);
        }
    }
}
