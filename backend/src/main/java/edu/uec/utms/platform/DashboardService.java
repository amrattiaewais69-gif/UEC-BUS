package edu.uec.utms.platform;

import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.subscription.ApplicationStatus;
import edu.uec.utms.subscription.PaymentStatus;
import edu.uec.utms.subscription.PaymentRepository;
import edu.uec.utms.subscription.PaymentStatus;
import edu.uec.utms.subscription.SubscriptionApplicationRepository;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Role-aware KPI summary for the dashboards (ARCHITECTURE §6).
 * Phase 1 counts come from tables that exist today; trip/GPS figures are zero
 * until Phase 2 starts writing them.
 */
@Service
public class DashboardService {

    private final BusRepository buses;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionApplicationRepository applications;
    private final PaymentRepository payments;
    private final JdbcTemplate jdbc;

    public DashboardService(BusRepository buses, SubscriptionRepository subscriptions,
                            SubscriptionApplicationRepository applications,
                            PaymentRepository payments, JdbcTemplate jdbc) {
        this.buses = buses;
        this.subscriptions = subscriptions;
        this.applications = applications;
        this.payments = payments;
        this.jdbc = jdbc;
    }

    public record DashboardSummary(
            long totalBuses,
            long activeBuses,
            long tripsToday,
            long activeSubscriptions,
            long studentsSubscribed,
            long employeesRiding,
            long waitingListSize,
            long occupiedSeats,
            long availableSeats,
            long pendingApplications,
            long pendingPayments,
            long boardingToday) {}

    @Transactional(readOnly = true)
    public DashboardSummary summary() {
        long totalBuses = buses.count();
        long activeBuses = buses.countByActiveTrue();
        long tripsToday = count(
                "SELECT COUNT(*) FROM trips WHERE trip_date = CURRENT_DATE");
        long activeSubscriptions = subscriptions.countByStatus(SubscriptionStatus.ACTIVE);
        long studentsSubscribed = subscriptions.countDistinctSubscribedStudents();
        long employeesRiding = count("""
                SELECT COUNT(*) FROM trip_passengers tp
                JOIN trips t ON t.id = tp.trip_id
                WHERE tp.passenger_type = 'EMPLOYEE' AND tp.boarded = TRUE
                  AND t.trip_date = CURRENT_DATE
                """);
        long waitingListSize = subscriptions.countByStatus(SubscriptionStatus.WAITING_LIST);
        long occupiedSeats = subscriptions.countOccupiedSeats();
        long capacity = count("""
                SELECT COALESCE(SUM(b.capacity), 0)
                FROM route_assignments ra
                JOIN buses b ON b.id = ra.bus_id
                WHERE ra.active = TRUE AND b.active = TRUE
                """);
        long availableSeats = Math.max(capacity - occupiedSeats, 0);
        long pendingApplications = applications.countByStatus(ApplicationStatus.PENDING_TRANSPORT_REVIEW);
        long pendingPayments = payments.countByStatus(PaymentStatus.UNVERIFIED);
        long boardingToday = count("""
                SELECT COUNT(*) FROM boarding_records
                WHERE result = 'APPROVED' AND boarded_at >= CURRENT_DATE
                """);

        return new DashboardSummary(totalBuses, activeBuses, tripsToday, activeSubscriptions,
                studentsSubscribed, employeesRiding, waitingListSize, occupiedSeats,
                availableSeats, pendingApplications, pendingPayments, boardingToday);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }
}
