package edu.uec.utms.platform;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Typed access to system settings with a short-lived cache.
 * Defaults live in code so a missing setting never breaks business logic.
 */
@Service
public class SettingService {

    private static final Logger log = LoggerFactory.getLogger(SettingService.class);
    private static final long CACHE_TTL_MS = 60_000;

    private final SystemSettingRepository repository;
    private final AuditService auditService;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public record CacheEntry(String value, long loadedAt) {}

    public record SettingDto(String key, String value, String type, String description) {}

    /** Client payload for PUT /settings (key + editable value/description). */
    public record SettingPatch(String key, String value, String description) {}

    private static final java.util.regex.Pattern KEY_PATTERN =
            java.util.regex.Pattern.compile("^[a-z0-9._-]{1,64}$");

    public SettingService(SystemSettingRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    public String getString(String key, String defaultValue) {
        CacheEntry entry = cache.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && now - entry.loadedAt() < CACHE_TTL_MS) {
            return entry.value();
        }
        String value = repository.findById(key).map(SystemSetting::getValue).orElse(null);
        if (value == null) {
            return defaultValue;
        }
        cache.put(key, new CacheEntry(value, now));
        return value;
    }

    public long getLong(String key, long defaultValue) {
        try {
            return Long.parseLong(getString(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            log.warn("Setting {} is not numeric; using default {}", key, defaultValue);
            return defaultValue;
        }
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String value = getString(key, String.valueOf(defaultValue));
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    @Transactional(readOnly = true)
    public List<SettingDto> getAll() {
        return repository.findAll().stream()
                .map(s -> new SettingDto(s.getSettingKey(), s.getValue(), s.getType(),
                        s.getDescription()))
                .sorted(java.util.Comparator.comparing(SettingDto::key))
                .toList();
    }

    @Transactional
    public void update(String key, String value, String description, CurrentUser actor) {
        SystemSetting setting = repository.findById(key).orElseGet(() -> {
            SystemSetting created = new SystemSetting();
            created.setSettingKey(key);
            created.setValue(value == null ? "" : value);
            created.setType("STRING");
            created.setDescription(description);
            return created;
        });
        String oldValue = setting.getValue();
        if (value != null) {
            setting.setValue(value);
        }
        if (description != null) {
            setting.setDescription(description);
        }
        setting.setUpdatedBy(actor == null ? null : actor.id());
        repository.save(setting);
        cache.remove(key);
        auditService.record(AuditAction.SETTINGS_UPDATE, "SystemSetting", key,
                Map.of("value", oldValue), Map.of("value", setting.getValue()));
    }

    /**
     * Bulk update used by the settings screen: only keys that already exist are
     * written (no silent key creation), invalid keys are rejected (422).
     */
    @Transactional
    public List<String> updateExisting(List<SettingPatch> patches, CurrentUser actor) {
        List<String> updated = new java.util.ArrayList<>();
        for (SettingPatch patch : patches) {
            if (patch.key() == null || !KEY_PATTERN.matcher(patch.key()).matches()) {
                throw new edu.uec.utms.common.error.ApiException(
                        edu.uec.utms.common.error.ErrorCode.VALIDATION_FAILED,
                        "Invalid setting key: " + patch.key());
            }
            if (repository.findById(patch.key()).isEmpty()) {
                continue; // unknown keys are ignored: the UI only shows real settings
            }
            update(patch.key(), patch.value(), patch.description(), actor);
            updated.add(patch.key());
        }
        return updated;
    }
}
