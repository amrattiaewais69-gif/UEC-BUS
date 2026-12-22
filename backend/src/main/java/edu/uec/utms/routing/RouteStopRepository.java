package edu.uec.utms.routing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteStopRepository extends JpaRepository<RouteStop, UUID> {

    List<RouteStop> findByRouteIdOrderBySequenceAsc(UUID routeId);

    @Query("SELECT s FROM RouteStop s WHERE s.route.id = :routeId AND s.active = TRUE ORDER BY s.sequence")
    List<RouteStop> findActiveByRoute(@Param("routeId") UUID routeId);

    boolean existsByRouteIdAndSequenceAndIdNot(UUID routeId, int sequence, UUID id);

    boolean existsByRouteIdAndSequence(UUID routeId, int sequence);

    Optional<RouteStop> findByIdAndRouteId(UUID id, UUID routeId);
}
