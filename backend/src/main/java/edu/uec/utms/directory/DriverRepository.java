package edu.uec.utms.directory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DriverRepository extends JpaRepository<Driver, UUID> {

    boolean existsByDriverNumberIgnoreCase(String driverNumber);

    Optional<Driver> findByDriverNumberIgnoreCase(String driverNumber);

    Optional<Driver> findByUserId(UUID userId);

    @Query("""
            SELECT d FROM Driver d
            WHERE (LOWER(d.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(d.driverNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Driver> search(@Param("q") String q, Pageable pageable);

    @Query("SELECT d FROM Driver d WHERE d.active = TRUE")
    java.util.List<Driver> findAllActive();
}
