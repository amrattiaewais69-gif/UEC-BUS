package edu.uec.utms.routing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteAssignmentRepository extends JpaRepository<RouteAssignment, UUID> {

    @Query("""
            SELECT a FROM RouteAssignment a
            JOIN FETCH a.route r JOIN FETCH a.bus b
            LEFT JOIN FETCH a.driver d LEFT JOIN FETCH a.subscriptionPeriod p
            WHERE r.id = :routeId
            ORDER BY b.busNumber
            """)
    List<RouteAssignment> findByRoute(@Param("routeId") UUID routeId);

    @Query("""
            SELECT a FROM RouteAssignment a
            JOIN FETCH a.route r JOIN FETCH a.bus b
            LEFT JOIN FETCH a.driver d LEFT JOIN FETCH a.subscriptionPeriod p
            WHERE a.id = :id
            """)
    Optional<RouteAssignment> findByIdDetailed(@Param("id") UUID id);

    boolean existsByRouteIdAndBusIdAndSubscriptionPeriodId(UUID routeId, UUID busId,
                                                           UUID periodId);

    boolean existsByRouteId(UUID routeId);

    boolean existsByBusId(UUID busId);

    boolean existsByDriverId(UUID driverId);

    boolean existsBySubscriptionPeriodId(UUID periodId);
}
