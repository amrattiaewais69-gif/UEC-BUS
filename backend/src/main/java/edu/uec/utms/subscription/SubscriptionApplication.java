package edu.uec.utms.subscription;

import edu.uec.utms.common.persistence.BaseEntity;
import edu.uec.utms.directory.Student;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteStop;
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

import java.math.BigDecimal;
import java.time.Instant;

/** Student transportation application incl. custom pickup request (spec §6, §9). */
@Getter
@Setter
@Entity
@Table(name = "subscription_applications")
public class SubscriptionApplication extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_period_id", nullable = false)
    private SubscriptionPeriod subscriptionPeriod;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pickup_point_id")
    private RouteStop pickupPoint;

    @Column(name = "custom_pickup_requested", nullable = false)
    private boolean customPickupRequested;

    @Column(name = "custom_location", length = 255)
    private String customLocation;

    @Column(name = "custom_address", length = 512)
    private String customAddress;

    @Column(name = "custom_latitude")
    private BigDecimal customLatitude;

    @Column(name = "custom_longitude")
    private BigDecimal customLongitude;

    @Column(name = "mobile", length = 32)
    private String mobile;

    @Column(name = "notes", length = 1024)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ApplicationStatus status = ApplicationStatus.PENDING_TRANSPORT_REVIEW;

    @Column(name = "review_note", length = 1024)
    private String reviewNote;

    @Column(name = "reviewed_by")
    private java.util.UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;
}
