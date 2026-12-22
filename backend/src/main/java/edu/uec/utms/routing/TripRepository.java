package edu.uec.utms.routing;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID>, JpaSpecificationExecutor<Trip> {

    @Query("SELECT t FROM Trip t JOIN FETCH t.route r JOIN FETCH t.bus b LEFT JOIN FETCH t.driver d WHERE t.id = :id")
    Trip findByIdDetailed(@Param("id") UUID id);

    /** Row-level seat lock: serializes boarding scans + capacity changes per trip. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByDriverIdAndTripDateAndStatusIn(UUID driverId, LocalDate tripDate,
                                                  TripStatus... statuses);

    @Query("""
            SELECT CASE WHEN COUNT(t) > 0 THEN TRUE ELSE FALSE END FROM Trip t
            WHERE t.driver.id = :driverId AND t.tripDate = :tripDate AND t.direction = :direction
              AND t.status NOT IN (edu.uec.utms.routing.TripStatus.COMPLETED,
                                   edu.uec.utms.routing.TripStatus.CANCELLED)
            """)
    boolean hasDriverConflict(@Param("driverId") UUID driverId,
                              @Param("tripDate") LocalDate tripDate,
                              @Param("direction") RouteDirection direction);

    List<Trip> findByRouteIdAndTripDateAndStatusIn(UUID routeId, LocalDate tripDate,
                                                   java.util.Collection<TripStatus> statuses);

    /** Filtered listing (null-safe Criteria; JPQL `:p IS NULL` breaks PG type inference). */
    @EntityGraph(attributePaths = {"route", "bus", "driver"})
    Page<Trip> findAll(Specification<Trip> spec, Pageable pageable);

    @Query("""
            SELECT t FROM Trip t
            JOIN FETCH t.route r JOIN FETCH t.bus b LEFT JOIN FETCH t.driver d
            WHERE t.driver.id = :driverId AND t.tripDate = :date
            ORDER BY t.scheduledStart ASC
            """)
    List<Trip> findDriverDay(@Param("driverId") UUID driverId, @Param("date") LocalDate date);
}
