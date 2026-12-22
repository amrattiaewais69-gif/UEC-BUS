package edu.uec.utms.routing;

import edu.uec.utms.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@Entity
@Table(name = "routes")
public class Route extends BaseEntity {

    @Column(name = "route_code", nullable = false, unique = true, length = 32)
    private String routeCode;

    @Column(name = "route_name", nullable = false, length = 128)
    private String routeName;

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "origin", nullable = false)
    private String origin;

    @Column(name = "destination", nullable = false)
    private String destination;

    @Column(name = "arrival_time", nullable = false)
    private LocalTime arrivalTime;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 32)
    private RouteDirection direction = RouteDirection.BIDIRECTIONAL;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
