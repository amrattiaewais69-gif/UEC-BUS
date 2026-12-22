package edu.uec.utms.tracking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TripGpsPointRepository extends JpaRepository<TripGpsPoint, Long> {

    List<TripGpsPoint> findByTripIdOrderByRecordedAtDesc(UUID tripId);

    @Query("""
            SELECT p FROM TripGpsPoint p
            WHERE p.trip.id = :tripId
            ORDER BY p.recordedAt DESC, p.id DESC
            LIMIT :limit
            """)
    List<TripGpsPoint> findLatestByTripId(@Param("tripId") UUID tripId, @Param("limit") int limit);

    @Query("""
            SELECT p FROM TripGpsPoint p
            WHERE p.trip.route.id = :routeId
            ORDER BY p.recordedAt DESC, p.id DESC
            LIMIT 1
            """)
    List<TripGpsPoint> findLatestByRouteId(@Param("routeId") UUID routeId);

    @Modifying
    @Query("DELETE FROM TripGpsPoint p WHERE p.recordedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);

    long countByTripId(UUID tripId);
}
