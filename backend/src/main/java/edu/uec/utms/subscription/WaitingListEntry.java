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

import java.time.Instant;

/** Waiting list entry — FIFO by requested_at by default (spec §15). */
@Getter
@Setter
@Entity
@Table(name = "waiting_list_entries")
public class WaitingListEntry extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pickup_point_id")
    private RouteStop pickupPoint;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_period_id", nullable = false)
    private SubscriptionPeriod subscriptionPeriod;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "priority", nullable = false)
    private int priority;

    @Column(name = "position", nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private WaitingListStatus status = WaitingListStatus.WAITING;

    @Column(name = "offered_at")
    private Instant offeredAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;
}
