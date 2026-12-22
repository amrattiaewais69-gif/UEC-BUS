package edu.uec.utms.subscription;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Subscription module DTOs (API.md sections 6-7, 12). */
public final class SubscriptionDtos {

    private SubscriptionDtos() {}

    // --------------------------------------------------------------- periods
    public record PeriodRequest(
            @NotBlank @Size(max = 128) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            Boolean active) {}

    public record PeriodResponse(UUID id, String name, LocalDate startDate, LocalDate endDate,
                                 boolean active) {}

    // ---------------------------------------------------------- applications
    public record ApplicationSubmitRequest(
            @NotNull UUID periodId,
            @NotNull UUID routeId,
            UUID pickupPointId,
            boolean customPickupRequested,
            @Size(max = 255) String customLocation,
            @Size(max = 512) String customAddress,
            BigDecimal customLatitude,
            BigDecimal customLongitude,
            @Size(max = 32) String mobile,
            @Size(max = 1024) String notes) {}

    public record ApplicationResponse(
            UUID id, UUID studentId, String studentNumber, String studentName, String facultyName,
            UUID periodId, String periodName, UUID routeId, String routeCode, String routeName,
            UUID pickupPointId, String pickupPointName,
            boolean customPickupRequested, String customLocation, String customAddress,
            String mobile, String notes, ApplicationStatus status, String reviewNote,
            String rejectionReason, Instant reviewedAt, Instant createdAt) {}

    /** Manager decision: approve an application into a PENDING_PAYMENT subscription. */
    public record ApplicationReviewRequest(UUID pickupPointId, UUID busId,
                                           @Size(max = 1024) String notes) {}

    public record ApplicationRejectRequest(@NotBlank @Size(max = 1024) String reason) {}

    // --------------------------------------------------------- subscriptions
    public record SubscriptionView(
            UUID id, UUID studentId, String studentNumber, String studentName, String facultyName,
            String mobile, UUID periodId, String periodName, UUID routeId, String routeCode,
            String routeName, UUID pickupPointId, String pickupPointName,
            UUID busId, String busNumber, Integer busCapacity,
            SubscriptionStatus status, LocalDate startDate, LocalDate endDate,
            Instant appliedAt, Instant approvedAt, Instant activatedAt) {}

    /** Manager assignment of bus + pickup point (Phase 1 has no automatic allocation). */
    public record AssignRequest(@NotNull UUID busId, @NotNull UUID pickupPointId) {}

    public record StatusChangeRequest(@NotNull SubscriptionStatus status,
                                      @Size(max = 512) String reason) {}

    public record CancelRequest(@NotBlank @Size(max = 512) String reason) {}

    // -------------------------------------------------------------- payments
    public record PaymentView(
            UUID id, UUID subscriptionId, UUID studentId, String studentNumber, String studentName,
            UUID routeId, String routeName, String periodName,
            BigDecimal amount, String currency, String reference, String notes,
            BigDecimal expectedAmount,
            PaymentStatus status, UUID verifiedBy, Instant verifiedAt,
            UUID rejectedBy, Instant rejectedAt, Instant createdAt) {}

    public record PaymentConfirmRequest(
            @NotNull @DecimalMin(value = "0.00") BigDecimal amount,
            @Size(max = 128) String reference,
            @Size(max = 1024) String notes) {}

    public record PaymentRejectRequest(@NotBlank @Size(max = 1024) String notes) {}
}
