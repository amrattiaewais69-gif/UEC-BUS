package edu.uec.utms.subscription;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface TripPassengerRepository extends JpaRepository<TripPassenger, UUID> {
    boolean existsByTripIdAndStudentIdAndBoardedTrue(UUID tripId, UUID studentId);
    boolean existsByTripIdAndEmployeeIdAndBoardedTrue(UUID tripId, UUID employeeId);
    java.util.List<TripPassenger> findByTripId(UUID tripId);
    java.util.Optional<TripPassenger> findByTripIdAndStudentId(UUID tripId, UUID studentId);
    java.util.Optional<TripPassenger> findByTripIdAndEmployeeId(UUID tripId, UUID employeeId);
}