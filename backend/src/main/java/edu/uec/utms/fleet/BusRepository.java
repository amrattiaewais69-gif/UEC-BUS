package edu.uec.utms.fleet;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BusRepository extends JpaRepository<Bus, UUID> {

    boolean existsByBusNumberIgnoreCase(String busNumber);

    Optional<Bus> findByBusNumberIgnoreCase(String busNumber);

    @Query("""
            SELECT b FROM Bus b LEFT JOIN FETCH b.driver LEFT JOIN FETCH b.backupDriver
            WHERE (LOWER(b.busNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(b.plateNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
              AND (:status IS NULL OR b.status = :status)
              AND (:active IS NULL OR b.active = :active)
            """)
    Page<Bus> search(@Param("q") String q, @Param("status") BusStatus status,
                     @Param("active") Boolean active, Pageable pageable);

    @Query("SELECT b FROM Bus b LEFT JOIN FETCH b.driver LEFT JOIN FETCH b.backupDriver WHERE b.id = :id")
    Optional<Bus> findByIdWithDrivers(@Param("id") UUID id);

    long countByActiveTrue();

    @Query("SELECT COALESCE(SUM(b.capacity), 0) FROM Bus b WHERE b.active = TRUE")
    long sumActiveCapacity();
}
