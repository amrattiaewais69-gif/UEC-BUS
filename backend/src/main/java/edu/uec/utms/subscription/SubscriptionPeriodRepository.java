package edu.uec.utms.subscription;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface SubscriptionPeriodRepository extends JpaRepository<SubscriptionPeriod, UUID> {

    boolean existsByNameIgnoreCase(String name);

    java.util.Optional<SubscriptionPeriod> findByNameIgnoreCase(String name);

    boolean existsByStartDateAndEndDate(LocalDate start, LocalDate end);

    java.util.List<SubscriptionPeriod> findByActiveTrueOrderByStartDateDesc();

    @Query("""
            SELECT p FROM SubscriptionPeriod p
            WHERE (LOWER(p.name) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<SubscriptionPeriod> search(@Param("q") String q, Pageable pageable);
}
