package edu.uec.utms.subscription;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    /** Live = not cancelled/expired (matches partial unique index predicate). */
    String LIVE = "('CANCELLED','EXPIRED')";

    @Query(value = """
            SELECT s FROM Subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus
            WHERE st.id = :studentId AND p.id = :periodId AND s.status NOT IN (edu.uec.utms.subscription.SubscriptionStatus.CANCELLED, edu.uec.utms.subscription.SubscriptionStatus.EXPIRED)
            """)
    Optional<Subscription> findLive(@Param("studentId") UUID studentId,
                                    @Param("periodId") UUID periodId);

    @Query("""
            SELECT s FROM Subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus
            WHERE st.userId = :userId
            ORDER BY s.appliedAt DESC
            """)
    List<Subscription> findByUserId(@Param("userId") UUID userId);

    @Query("""
            SELECT s FROM Subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus
            WHERE (:status IS NULL OR s.status = :status)
              AND (:routeId IS NULL OR r.id = :routeId)
              AND (:periodId IS NULL OR p.id = :periodId)
              AND (LOWER(st.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                   OR LOWER(st.studentNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Subscription> search(@Param("status") SubscriptionStatus status,
                              @Param("routeId") UUID routeId,
                              @Param("periodId") UUID periodId,
                              @Param("q") String q, Pageable pageable);

    @Query("""
            SELECT s FROM Subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus
            WHERE s.id = :id
            """)
    Optional<Subscription> findByIdDetailed(@Param("id") UUID id);

    /** ACTIVE subscriptions for a route+period, oldest application first (allocation order). */
    @Query("""
            SELECT s FROM Subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            LEFT JOIN FETCH s.pickupPoint LEFT JOIN FETCH s.bus
            WHERE r.id = :routeId AND p.id = :periodId
              AND s.status = edu.uec.utms.subscription.SubscriptionStatus.ACTIVE
            ORDER BY s.appliedAt ASC
            """)
    List<Subscription> findActiveByRouteAndPeriod(@Param("routeId") UUID routeId,
                                                 @Param("periodId") UUID periodId);

    long countByStatus(SubscriptionStatus status);

    /** Distinct students with a live (not cancelled/expired) subscription. */
    @Query("""
            SELECT COUNT(DISTINCT s.student.id) FROM Subscription s
            WHERE s.status <> edu.uec.utms.subscription.SubscriptionStatus.CANCELLED
              AND s.status <> edu.uec.utms.subscription.SubscriptionStatus.EXPIRED
            """)
    long countDistinctSubscribedStudents();

    boolean existsBySubscriptionPeriodId(UUID periodId);

    boolean existsByRouteId(UUID routeId);

    boolean existsByStudentId(UUID studentId);

    boolean existsByBusId(UUID busId);

    /** Seats occupied on buses (PAID+ACTIVE subscribers with an assigned bus). */
    @Query("SELECT COUNT(s) FROM Subscription s WHERE s.bus IS NOT NULL AND s.status IN (edu.uec.utms.subscription.SubscriptionStatus.PAID, edu.uec.utms.subscription.SubscriptionStatus.ACTIVE)")
    long countOccupiedSeats();

    long countByStatusAndBusIsNotNull(SubscriptionStatus status);
}
