package edu.uec.utms.boarding;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface BoardingRecordRepository extends JpaRepository<BoardingRecord, UUID> {
    boolean existsByTripIdAndStudentIdAndResult(UUID tripId, UUID studentId, BoardingRecord.BoardingResult result);
    boolean existsByTripIdAndEmployeeIdAndResult(UUID tripId, UUID employeeId, BoardingRecord.BoardingResult result);

    /** Monitor view without N+1 (passenger + trip graph fetched eagerly). */
    @Query("""
            SELECT br FROM BoardingRecord br
            LEFT JOIN FETCH br.student LEFT JOIN FETCH br.employee
            LEFT JOIN FETCH br.trip t LEFT JOIN FETCH t.route
            LEFT JOIN FETCH t.bus LEFT JOIN FETCH t.driver
            LEFT JOIN FETCH br.scannedBy
            WHERE br.trip.id = :tripId
            ORDER BY br.boardedAt DESC
            """)
    java.util.List<BoardingRecord> findByTripIdDetailed(@Param("tripId") UUID tripId);

    java.util.List<BoardingRecord> findByTripIdOrderByBoardedAtDesc(UUID tripId);
    /** Own approved rides (employee dashboard) — graph fetched, no N+1. */
    @Query("""
            SELECT br FROM BoardingRecord br
            LEFT JOIN FETCH br.trip t LEFT JOIN FETCH t.route
            LEFT JOIN FETCH t.bus LEFT JOIN FETCH t.driver
            WHERE br.employee.id = :employeeId
            ORDER BY br.boardedAt DESC
            """)
    java.util.List<BoardingRecord> findByEmployeeIdDetailed(
            @Param("employeeId") UUID employeeId,
            org.springframework.data.domain.Pageable pageable);
}