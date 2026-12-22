package edu.uec.utms.fleet;

import edu.uec.utms.common.persistence.BaseEntity;
import edu.uec.utms.directory.Driver;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "buses")
public class Bus extends BaseEntity {

    @Column(name = "bus_number", nullable = false, unique = true, length = 32)
    private String busNumber;

    @Column(name = "plate_number", length = 32)
    private String plateNumber;

    @Column(name = "capacity", nullable = false)
    private int capacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private BusStatus status = BusStatus.AVAILABLE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_id")
    private Driver driver;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "backup_driver_id")
    private Driver backupDriver;

    @Column(name = "gps_device_id", length = 64)
    private String gpsDeviceId;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
