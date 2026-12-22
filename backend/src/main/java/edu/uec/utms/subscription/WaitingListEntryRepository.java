package edu.uec.utms.subscription;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface WaitingListEntryRepository extends JpaRepository<WaitingListEntry, UUID> {

    long countByStatus(WaitingListStatus status);

    @Query("""
            SELECT w FROM WaitingListEntry w
            JOIN FETCH w.student st JOIN FETCH w.route r JOIN FETCH w.subscriptionPeriod p
            WHERE (:routeId IS NULL OR r.id = :routeId)
              AND (:status IS NULL OR w.status = :status)
            ORDER BY w.priority DESC, w.requestedAt ASC
            """)
    List<WaitingListEntry> findOrdered(@Param("routeId") UUID routeId,
                                       @Param("status") WaitingListStatus status);

    /** Next FIFO position for a route+period. */
    @Query("SELECT COALESCE(MAX(w.position), 0) + 1 FROM WaitingListEntry w WHERE w.route.id = :routeId AND w.subscriptionPeriod.id = :periodId")
    int nextPosition(@Param("routeId") UUID routeId, @Param("periodId") UUID periodId);

    boolean existsByStudentIdAndSubscriptionPeriodIdAndRouteIdAndStatusIn(
            UUID studentId, UUID periodId, UUID routeId, List<WaitingListStatus> statuses);
}
