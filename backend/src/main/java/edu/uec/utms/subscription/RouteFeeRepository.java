package edu.uec.utms.subscription;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RouteFeeRepository extends JpaRepository<RouteFee, UUID>, JpaSpecificationExecutor<RouteFee> {

    Optional<RouteFee> findByRouteIdAndSubscriptionPeriodIdAndActiveTrue(UUID routeId, UUID periodId);

    Optional<RouteFee> findByRouteIdAndSubscriptionPeriodId(UUID routeId, UUID periodId);

    @Query("SELECT f FROM RouteFee f JOIN FETCH f.route r JOIN FETCH f.subscriptionPeriod p WHERE f.id = :id")
    Optional<RouteFee> findByIdDetailed(@Param("id") UUID id);

    /** Null-safe filtered listing (JPQL `:p IS NULL` breaks PG type inference). */
    @EntityGraph(attributePaths = {"route", "subscriptionPeriod"})
    Page<RouteFee> findAll(Specification<RouteFee> spec, Pageable pageable);
}
