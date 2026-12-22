package edu.uec.utms.routing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteRepository extends JpaRepository<Route, UUID> {

    boolean existsByRouteCodeIgnoreCase(String routeCode);

    @Query("""
            SELECT r FROM Route r
            WHERE (LOWER(r.routeCode) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(r.routeName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
              AND (:active IS NULL OR r.active = :active)
            """)
    Page<Route> search(@Param("q") String q, @Param("active") Boolean active, Pageable pageable);

    @Query("SELECT r FROM Route r WHERE r.active = TRUE")
    List<Route> findAllActive();

    Optional<Route> findByRouteCodeIgnoreCase(String routeCode);
}
