package edu.uec.utms.subscription;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findBySubscriptionId(UUID subscriptionId);

    @Query("""
            SELECT p FROM Payment p
            JOIN FETCH p.subscription s JOIN FETCH s.student st JOIN FETCH s.route r
            LEFT JOIN FETCH s.subscriptionPeriod
            WHERE (:status IS NULL OR p.status = :status)
              AND (:routeId IS NULL OR r.id = :routeId)
              AND (:studentId IS NULL OR st.id = :studentId)
              AND (LOWER(st.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                   OR LOWER(st.studentNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                   OR LOWER(p.reference) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Payment> search(@Param("status") PaymentStatus status, @Param("q") String q,
                         @Param("routeId") UUID routeId,
                         @Param("studentId") UUID studentId, Pageable pageable);

    @Query("""
            SELECT p FROM Payment p
            JOIN FETCH p.subscription s JOIN FETCH s.student st JOIN FETCH s.route r
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus LEFT JOIN FETCH s.subscriptionPeriod
            WHERE p.id = :id
            """)
    Optional<Payment> findByIdDetailed(@Param("id") UUID id);

    long countByStatus(PaymentStatus status);
}
