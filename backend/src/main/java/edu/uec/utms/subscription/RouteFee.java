package edu.uec.utms.subscription;

import edu.uec.utms.common.persistence.BaseEntity;
import edu.uec.utms.routing.Route;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Official subscription fee for one (route x period). */
@Getter
@Setter
@Entity
@Table(name = "route_fees", uniqueConstraints = {
        @UniqueConstraint(name = "uq_route_fees_route_period",
                columnNames = {"route_id", "subscription_period_id"})
})
public class RouteFee extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_period_id", nullable = false)
    private SubscriptionPeriod subscriptionPeriod;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "EGP";

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
