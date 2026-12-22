package edu.uec.utms.subscription;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface QrCredentialRepository extends JpaRepository<QrCredential, UUID> {
    Optional<QrCredential> findByTokenHash(String tokenHash);

    @Query("""
            SELECT q FROM QrCredential q
            JOIN FETCH q.subscription s
            JOIN FETCH s.student st JOIN FETCH s.route r JOIN FETCH s.subscriptionPeriod p
            WHERE q.tokenHash = :tokenHash""")
    Optional<QrCredential> findByTokenHashDetailed(@Param("tokenHash") String tokenHash);

    java.util.List<QrCredential> findBySubscriptionIdAndStatusOrderByIssuedAtDesc(
            UUID subscriptionId, QrCredential.QrStatus status);

    @Query("""
            SELECT q FROM QrCredential q JOIN FETCH q.subscription s
            WHERE s.student.id = :studentId AND q.status = :status
            ORDER BY q.issuedAt DESC""")
    java.util.List<QrCredential> findActiveByStudentId(
            @Param("studentId") UUID studentId, @Param("status") QrCredential.QrStatus status);
}