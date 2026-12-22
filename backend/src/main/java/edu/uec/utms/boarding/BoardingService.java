package edu.uec.utms.boarding;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.Employee;
import edu.uec.utms.directory.EmployeeRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.identity.User;
import edu.uec.utms.identity.UserRepository;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.Trip;
import edu.uec.utms.routing.TripRepository;
import edu.uec.utms.routing.TripStatus;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import edu.uec.utms.security.RefreshTokenService;
import edu.uec.utms.subscription.QrCredential;
import edu.uec.utms.subscription.QrCredentialRepository;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import edu.uec.utms.subscription.TripPassenger;
import edu.uec.utms.subscription.TripPassengerRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Boarding scan validation (spec §17, API.md §13). The scan endpoint always
 * returns HTTP 200 with an APPROVED/DENIED envelope so driver devices get a
 * fast, uniform answer; DENIED answers carry a machine-readable
 * {@code denialCode} and never disclose passenger PII.
 *
 * <p>Each scan runs in a single transaction holding a pessimistic write lock
 * on the trip row, so concurrent scans cannot overfill the bus and the first
 * APPROVED insert wins via the partial unique indexes (losers get a duplicate
 * conflict mapped to QR_ALREADY_USED).</p>
 */
@Service
public class BoardingService {

    public record ScanRequest(
            @NotNull UUID tripId,
            @NotNull @NotBlank String token,
            @Size(max = 255) String deviceInfo) {}

    public record EmployeeBoardRequest(
            @NotNull UUID tripId,
            @NotNull UUID employeeId,
            @Size(max = 255) String deviceInfo) {}

    public record ScanResult(
            String result, String denialCode, UUID tripId, RouteDirection direction,
            Instant boardedAt, UUID boardingId, String passengerType,
            String passengerName, String reference) {}

    public record BoardingRow(
            UUID boardingId, String result, String denialCode, RouteDirection direction,
            Instant boardedAt, String passengerType, String passengerName,
            String reference, String scannedBy) {}

    public record MyRide(
            UUID boardingId, UUID tripId, String routeCode, String busNumber,
            RouteDirection direction, Instant boardedAt) {}

    private final TripRepository tripRepository;
    private final QrCredentialRepository credentialRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TripPassengerRepository passengerRepository;
    private final BoardingRecordRepository boardingRepository;
    private final DailyUsageRepository dailyUsageRepository;
    private final DriverRepository driverRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public BoardingService(TripRepository tripRepository,
                           QrCredentialRepository credentialRepository,
                           SubscriptionRepository subscriptionRepository,
                           TripPassengerRepository passengerRepository,
                           BoardingRecordRepository boardingRepository,
                           DailyUsageRepository dailyUsageRepository,
                           DriverRepository driverRepository,
                           EmployeeRepository employeeRepository,
                           UserRepository userRepository,
                           AuditService auditService) {
        this.tripRepository = tripRepository;
        this.credentialRepository = credentialRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passengerRepository = passengerRepository;
        this.boardingRepository = boardingRepository;
        this.dailyUsageRepository = dailyUsageRepository;
        this.driverRepository = driverRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ScanResult scan(UUID tripId, String rawToken, String deviceInfo) {
        CurrentUser actor = CurrentUser.require();
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> ApiException.notFound("Trip"));
        User scanner = userRepository.findById(actor.id()).orElse(null);
        if (!canScan(actor, trip)) {
            return denied(trip, null, null, null, null, "UNAUTHORIZED_SCANNER", scanner, deviceInfo);
        }
        String tripState = openTripState(trip);
        if (tripState != null) {
            return denied(trip, null, null, null, null, tripState, scanner, deviceInfo);
        }
        QrCredential cred = credentialRepository
                .findByTokenHashDetailed(RefreshTokenService.sha256(rawToken)).orElse(null);
        if (cred == null) {
            return denied(trip, null, null, null, null, "QR_INVALID", scanner, deviceInfo);
        }
        if (cred.getStatus() == QrCredential.QrStatus.REVOKED
                || cred.getStatus() == QrCredential.QrStatus.REPLACED) {
            return denied(trip, null, null, null, cred, "QR_REVOKED", scanner, deviceInfo);
        }
        if (cred.getStatus() == QrCredential.QrStatus.EXPIRED
                || (cred.getExpiresAt() != null && cred.getExpiresAt().isBefore(Instant.now()))) {
            if (cred.getStatus() == QrCredential.QrStatus.ACTIVE) {
                cred.setStatus(QrCredential.QrStatus.EXPIRED);
                credentialRepository.save(cred);
            }
            return denied(trip, null, null, null, cred, "QR_EXPIRED", scanner, deviceInfo);
        }
        Subscription sub = cred.getSubscription();
        if (sub.getStatus() != SubscriptionStatus.ACTIVE) {
            return denied(trip, sub, null, null, cred, "SUBSCRIPTION_NOT_ACTIVE", scanner, deviceInfo);
        }
        if (sub.getStartDate() != null && trip.getTripDate().isBefore(sub.getStartDate())) {
            return denied(trip, sub, null, null, cred, "SUBSCRIPTION_NOT_ACTIVE", scanner, deviceInfo);
        }
        if (sub.getEndDate() != null && trip.getTripDate().isAfter(sub.getEndDate())) {
            return denied(trip, sub, null, null, cred, "SUBSCRIPTION_EXPIRED", scanner, deviceInfo);
        }
        if (!sub.getRoute().getId().equals(trip.getRoute().getId())) {
            return denied(trip, sub, null, null, cred, "QR_WRONG_ROUTE", scanner, deviceInfo);
        }
        Student student = sub.getStudent();
        if (student == null || !student.isActive()) {
            return denied(trip, sub, null, null, cred, "SUBSCRIPTION_NOT_ACTIVE", scanner, deviceInfo);
        }
        if (boardingRepository.existsByTripIdAndStudentIdAndResult(
                tripId, student.getId(), BoardingRecord.BoardingResult.APPROVED)) {
            return denied(trip, sub, student, null, cred, "QR_ALREADY_USED", scanner, deviceInfo);
        }
        boolean morning = trip.getDirection() == RouteDirection.MORNING_TO_UNIVERSITY;
        DailyUsage usage = dailyUsageRepository
                .findByStudentIdAndServiceDate(student.getId(), trip.getTripDate()).orElse(null);
        if (usage != null && (morning ? usage.isMorningUsed() : usage.isEveningUsed())) {
            return denied(trip, sub, student, null, cred, "QR_ALREADY_USED", scanner, deviceInfo);
        }
        if (trip.getPassengerCount() >= trip.getBus().getCapacity()) {
            return denied(trip, sub, student, null, cred, "CAPACITY_FULL", scanner, deviceInfo);
        }
        BoardingRecord rec = new BoardingRecord();
        rec.setTrip(trip);
        rec.setSubscription(sub);
        rec.setStudent(student);
        rec.setQrCredential(cred);
        rec.setDirection(trip.getDirection());
        rec.setPickupStop(sub.getPickupPoint());
        rec.setBoardedAt(Instant.now());
        rec.setResult(BoardingRecord.BoardingResult.APPROVED);
        rec.setScannedBy(scanner);
        rec.setDeviceInfo(deviceInfo);
        boardingRepository.save(rec);

        TripPassenger tp = passengerRepository
                .findByTripIdAndStudentId(tripId, student.getId()).orElseGet(() -> {
                    TripPassenger created = new TripPassenger();
                    created.setTrip(trip);
                    created.setPassengerType(TripPassenger.PassengerType.STUDENT);
                    created.setStudent(student);
                    created.setPickupStop(sub.getPickupPoint());
                    return created;
                });
        tp.setBoarded(true);
        passengerRepository.save(tp);

        if (usage == null) {
            usage = new DailyUsage();
            usage.setStudent(student);
            usage.setServiceDate(trip.getTripDate());
        }
        if (morning) {
            usage.setMorningUsed(true);
            usage.setMorningBoardingId(rec.getId());
        } else {
            usage.setEveningUsed(true);
            usage.setEveningBoardingId(rec.getId());
        }
        usage.setUpdatedAt(Instant.now());
        dailyUsageRepository.save(usage);

        student.setConsecutiveNoShows(0);
        trip.setPassengerCount(trip.getPassengerCount() + 1);
        auditService.record(AuditAction.QR_SCAN, "BoardingRecord", rec.getId(),
                null, Map.of("tripId", tripId.toString(), "studentId", student.getId().toString()));
        return new ScanResult("APPROVED", null, tripId, trip.getDirection(), rec.getBoardedAt(),
                rec.getId(), "STUDENT", student.getFullName(), student.getStudentNumber());
    }

    @Transactional
    public ScanResult boardEmployee(UUID tripId, UUID employeeId, String deviceInfo) {
        CurrentUser actor = CurrentUser.require();
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> ApiException.notFound("Trip"));
        User scanner = userRepository.findById(actor.id()).orElse(null);
        if (!canScan(actor, trip)) {
            return denied(trip, null, null, null, null, "UNAUTHORIZED_SCANNER", scanner, deviceInfo);
        }
        String tripState = openTripState(trip);
        if (tripState != null) {
            return denied(trip, null, null, null, null, tripState, scanner, deviceInfo);
        }
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> ApiException.notFound("Employee"));
        if (!employee.isActive() || !employee.isTransportEligible()) {
            return denied(trip, null, null, employee, null, "EMPLOYEE_NOT_ELIGIBLE", scanner, deviceInfo);
        }
        if (boardingRepository.existsByTripIdAndEmployeeIdAndResult(
                tripId, employeeId, BoardingRecord.BoardingResult.APPROVED)) {
            return denied(trip, null, null, employee, null, "QR_ALREADY_USED", scanner, deviceInfo);
        }
        if (trip.getPassengerCount() >= trip.getBus().getCapacity()) {
            return denied(trip, null, null, employee, null, "CAPACITY_FULL", scanner, deviceInfo);
        }
        BoardingRecord rec = new BoardingRecord();
        rec.setTrip(trip);
        rec.setEmployee(employee);
        rec.setDirection(trip.getDirection());
        rec.setBoardedAt(Instant.now());
        rec.setResult(BoardingRecord.BoardingResult.APPROVED);
        rec.setScannedBy(scanner);
        rec.setDeviceInfo(deviceInfo);
        boardingRepository.save(rec);

        TripPassenger tp = passengerRepository
                .findByTripIdAndEmployeeId(tripId, employeeId).orElseGet(() -> {
                    TripPassenger created = new TripPassenger();
                    created.setTrip(trip);
                    created.setPassengerType(TripPassenger.PassengerType.EMPLOYEE);
                    created.setEmployee(employee);
                    return created;
                });
        tp.setBoarded(true);
        passengerRepository.save(tp);

        trip.setPassengerCount(trip.getPassengerCount() + 1);
        auditService.record(AuditAction.EMPLOYEE_BOARDING, "BoardingRecord", rec.getId(),
                null, Map.of("tripId", tripId.toString(), "employeeId", employeeId.toString()));
        return new ScanResult("APPROVED", null, tripId, trip.getDirection(), rec.getBoardedAt(),
                rec.getId(), "EMPLOYEE", employee.getFullName(), employee.getEmployeeNumber());
    }

    @Transactional(readOnly = true)
    public List<BoardingRow> tripBoarding(UUID tripId) {
        CurrentUser actor = CurrentUser.require();
        Trip trip = tripRepository.findByIdDetailed(tripId);
        if (trip == null) {
            throw ApiException.notFound("Trip");
        }
        if (!actor.has(Permissions.TRIP_MONITOR) && !canScan(actor, trip)) {
            throw ApiException.forbidden();
        }
        return boardingRepository.findByTripIdDetailed(tripId).stream()
                .map(rec -> {
                    String type = null, name = null, ref = null;
                    if (rec.getStudent() != null) {
                        type = "STUDENT";
                        name = rec.getStudent().getFullName();
                        ref = rec.getStudent().getStudentNumber();
                    } else if (rec.getEmployee() != null) {
                        type = "EMPLOYEE";
                        name = rec.getEmployee().getFullName();
                        ref = rec.getEmployee().getEmployeeNumber();
                    }
                    String by = rec.getScannedBy() != null ? rec.getScannedBy().getDisplayName() : null;
                    return new BoardingRow(rec.getId(), rec.getResult().name(), rec.getDenialCode(),
                            rec.getDirection(), rec.getBoardedAt(), type, name, ref, by);
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<MyRide> myRides(org.springframework.data.domain.Pageable pageable) {
        CurrentUser actor = CurrentUser.require();
        Employee employee = employeeRepository.findByUserId(actor.id())
                .orElseThrow(() -> ApiException.notFound("Employee profile"));
        return boardingRepository
                .findByEmployeeIdDetailed(employee.getId(), pageable).stream()
                .filter(rec -> rec.getResult() == BoardingRecord.BoardingResult.APPROVED)
                .map(rec -> new MyRide(
                        rec.getId(), rec.getTrip().getId(),
                        rec.getTrip().getRoute().getRouteCode(),
                        rec.getTrip().getBus().getBusNumber(),
                        rec.getDirection(), rec.getBoardedAt()))
                .toList();
    }

    // ------------------------------------------------------------------ internals

    /** Managers may scan anywhere; drivers only on their own trips. */
    private boolean canScan(CurrentUser actor, Trip trip) {
        if (actor.has(Permissions.TRIP_MANAGE)) {
            return true;
        }
        Driver driver = driverRepository.findByUserId(actor.id()).orElse(null);
        return driver != null && trip.getDriver() != null
                && trip.getDriver().getId().equals(driver.getId());
    }

    /** Null when the trip accepts boarding, otherwise the denial code. */
    private static String openTripState(Trip trip) {
        if (trip.getStatus() == TripStatus.CANCELLED || trip.getStatus() == TripStatus.COMPLETED) {
            return "TRIP_CLOSED";
        }
        if (trip.getStatus() != TripStatus.BOARDING && trip.getStatus() != TripStatus.IN_PROGRESS) {
            return "TRIP_NOT_ACTIVE";
        }
        return null;
    }

    private ScanResult denied(Trip trip, Subscription sub, Student student, Employee employee,
                              QrCredential cred, String denialCode, User scanner, String deviceInfo) {
        BoardingRecord rec = new BoardingRecord();
        rec.setTrip(trip);
        rec.setSubscription(sub);
        rec.setStudent(student);
        rec.setEmployee(employee);
        rec.setQrCredential(cred);
        rec.setDirection(trip.getDirection());
        rec.setPickupStop(sub != null ? sub.getPickupPoint() : null);
        rec.setBoardedAt(Instant.now());
        rec.setResult(BoardingRecord.BoardingResult.DENIED);
        rec.setDenialCode(denialCode);
        rec.setScannedBy(scanner);
        rec.setDeviceInfo(deviceInfo);
        boardingRepository.save(rec);
        return new ScanResult("DENIED", denialCode, trip.getId(), trip.getDirection(),
                rec.getBoardedAt(), rec.getId(), null, null, null);
    }
}
