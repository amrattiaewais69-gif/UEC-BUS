package edu.uec.utms.subscription;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SubscriptionApplicationRepository extends JpaRepository<SubscriptionApplication, UUID> {

    @Query("""
            SELECT a FROM SubscriptionApplication a
            JOIN FETCH a.student s JOIN FETCH a.route r JOIN FETCH a.subscriptionPeriod p
            LEFT JOIN FETCH a.pickupPoint
            WHERE (:status IS NULL OR a.status = :status)
              AND (LOWER(s.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                   OR LOWER(s.studentNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            ORDER BY a.createdAt DESC
            """)
    Page<SubscriptionApplication> search(@Param("status") ApplicationStatus status,
                                         @Param("q") String q, Pageable pageable);

    @Query("""
            SELECT a FROM SubscriptionApplication a
            JOIN FETCH a.student s JOIN FETCH a.route r JOIN FETCH a.subscriptionPeriod p
            LEFT JOIN FETCH a.pickupPoint
            WHERE a.student.id = (SELECT st.id FROM Student st WHERE st.userId = :userId)
            ORDER BY a.createdAt DESC
            """)
    List<SubscriptionApplication> findByUser(@Param("userId") UUID userId);

    @Query("""
            SELECT a FROM SubscriptionApplication a
            JOIN FETCH a.student s JOIN FETCH a.route r JOIN FETCH a.subscriptionPeriod p
            LEFT JOIN FETCH a.pickupPoint
            WHERE a.id = :id
            """)
    java.util.Optional<SubscriptionApplication> findByIdDetailed(@Param("id") UUID id);

    long countByStatus(ApplicationStatus status);

    boolean existsBySubscriptionPeriodId(UUID periodId);

    boolean existsByRouteId(UUID routeId);

    boolean existsByStudentId(UUID studentId);
}
