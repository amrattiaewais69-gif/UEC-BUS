package edu.uec.utms.boarding;

import edu.uec.utms.directory.Employee;
import edu.uec.utms.directory.Student;
import edu.uec.utms.identity.User;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.Trip;
import edu.uec.utms.subscription.QrCredential;
import edu.uec.utms.subscription.Subscription;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "boarding_records")
public class BoardingRecord {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "qr_credential_id")
    private QrCredential qrCredential;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 32)
    private RouteDirection direction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pickup_stop_id")
    private RouteStop pickupStop;

    @Column(name = "boarded_at", nullable = false)
    private Instant boardedAt = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 16)
    private BoardingResult result;

    @Column(name = "denial_code", length = 64)
    private String denialCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scanned_by")
    private User scannedBy;

    @Column(name = "device_info", length = 255)
    private String deviceInfo;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID();
        if (boardedAt == null) boardedAt = Instant.now();
        if (createdAt == null) createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public enum BoardingResult {
        APPROVED, DENIED
    }

    public Trip getTrip() { return trip; }
    public void setTrip(Trip trip) { this.trip = trip; }

    public Subscription getSubscription() { return subscription; }
    public void setSubscription(Subscription subscription) { this.subscription = subscription; }

    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }

    public QrCredential getQrCredential() { return qrCredential; }
    public void setQrCredential(QrCredential qrCredential) { this.qrCredential = qrCredential; }

    public RouteDirection getDirection() { return direction; }
    public void setDirection(RouteDirection direction) { this.direction = direction; }

    public RouteStop getPickupStop() { return pickupStop; }
    public void setPickupStop(RouteStop pickupStop) { this.pickupStop = pickupStop; }

    public Instant getBoardedAt() { return boardedAt; }
    public void setBoardedAt(Instant boardedAt) { this.boardedAt = boardedAt; }

    public BoardingResult getResult() { return result; }
    public void setResult(BoardingResult result) { this.result = result; }

    public String getDenialCode() { return denialCode; }
    public void setDenialCode(String denialCode) { this.denialCode = denialCode; }

    public User getScannedBy() { return scannedBy; }
    public void setScannedBy(User scannedBy) { this.scannedBy = scannedBy; }

    public String getDeviceInfo() { return deviceInfo; }
    public void setDeviceInfo(String deviceInfo) { this.deviceInfo = deviceInfo; }
}