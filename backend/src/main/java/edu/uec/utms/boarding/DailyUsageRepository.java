package edu.uec.utms.boarding;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface DailyUsageRepository extends JpaRepository<DailyUsage, UUID> {
    Optional<DailyUsage> findByStudentIdAndServiceDate(UUID studentId, LocalDate serviceDate);
}