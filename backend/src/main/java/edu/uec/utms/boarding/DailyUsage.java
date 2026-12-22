package edu.uec.utms.boarding;

import edu.uec.utms.directory.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "daily_usage", uniqueConstraints = {
        @UniqueConstraint(name = "uq_daily_usage_student_date", columnNames = {"student_id", "service_date"})
})
public class DailyUsage {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "morning_used", nullable = false)
    private boolean morningUsed = false;

    @Column(name = "evening_used", nullable = false)
    private boolean eveningUsed = false;

    @Column(name = "morning_boarding_id")
    private UUID morningBoardingId;

    @Column(name = "evening_boarding_id")
    private UUID eveningBoardingId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID();
        if (updatedAt == null) updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }

    public LocalDate getServiceDate() { return serviceDate; }
    public void setServiceDate(LocalDate serviceDate) { this.serviceDate = serviceDate; }

    public boolean isMorningUsed() { return morningUsed; }
    public void setMorningUsed(boolean morningUsed) { this.morningUsed = morningUsed; }

    public boolean isEveningUsed() { return eveningUsed; }
    public void setEveningUsed(boolean eveningUsed) { this.eveningUsed = eveningUsed; }

    public UUID getMorningBoardingId() { return morningBoardingId; }
    public void setMorningBoardingId(UUID morningBoardingId) { this.morningBoardingId = morningBoardingId; }

    public UUID getEveningBoardingId() { return eveningBoardingId; }
    public void setEveningBoardingId(UUID eveningBoardingId) { this.eveningBoardingId = eveningBoardingId; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}