package edu.uec.utms.platform;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Runtime configuration key/value (spec §58). */
@Getter
@Setter
@Entity
@Table(name = "system_settings")
public class SystemSetting {

    @Id
    @Column(name = "`key`", nullable = false, length = 128)
    private String settingKey;

    @Column(name = "value", nullable = false)
    private String value;

    @Column(name = "type", nullable = false, length = 16)
    private String type = "STRING";

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "updated_by")
    private java.util.UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    void onCreate() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
