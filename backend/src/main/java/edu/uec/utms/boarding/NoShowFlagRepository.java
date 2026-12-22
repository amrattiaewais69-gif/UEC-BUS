package edu.uec.utms.boarding;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface NoShowFlagRepository extends JpaRepository<NoShowFlag, UUID> {
    boolean existsByStudentIdAndTripId(UUID studentId, UUID tripId);
    java.util.List<NoShowFlag> findByTripId(UUID tripId);
}