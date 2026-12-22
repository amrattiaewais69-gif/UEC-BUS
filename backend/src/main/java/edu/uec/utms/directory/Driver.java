package edu.uec.utms.directory;

import edu.uec.utms.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "drivers")
public class Driver extends BaseEntity {

    @Column(name = "user_id", unique = true)
    private java.util.UUID userId;

    @Column(name = "driver_number", nullable = false, unique = true, length = 32)
    private String driverNumber;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "license_number", length = 64)
    private String licenseNumber;

    @Column(name = "mobile", length = 32)
    private String mobile;

    @Column(name = "email", unique = true)
    private String email;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
