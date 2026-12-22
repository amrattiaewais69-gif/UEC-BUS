package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Student;
import edu.uec.utms.notify.EmailService;
import edu.uec.utms.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Manual payment verification (spec §13): the accounting role confirms or
 * rejects an UNVERIFIED payment; confirmation advances the subscription to PAID.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final AuditService auditService;
    private final EmailService emailService;
    private final edu.uec.utms.notify.NotificationService notificationService;
    private final edu.uec.utms.identity.UserRepository userRepository;

    public PaymentService(PaymentRepository payments, AuditService auditService,
                          EmailService emailService,
                          edu.uec.utms.notify.NotificationService notificationService,
                          edu.uec.utms.identity.UserRepository userRepository) {
        this.payments = payments;
        this.auditService = auditService;
        this.emailService = emailService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------ read
    @Transactional(readOnly = true)
    public Page<SubscriptionDtos.PaymentView> page(PaymentStatus status, String q, UUID routeId,
                                                   UUID studentId, Pageable pageable) {
        String needle = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
        return payments.search(status, needle, routeId, studentId, pageable).map(this::toView);
    }

    @Transactional(readOnly = true)
    public SubscriptionDtos.PaymentView get(UUID id) {
        return toView(require(id));
    }

    // --------------------------------------------------------------- decide
    @Transactional
    public SubscriptionDtos.PaymentView confirm(UUID id,
                                                SubscriptionDtos.PaymentConfirmRequest request,
                                                CurrentUser actor) {
        Payment payment = require(id);
        if (payment.getStatus() == PaymentStatus.PAID
                || payment.getStatus() == PaymentStatus.REFUNDED) {
            throw new ApiException(ErrorCode.PAYMENT_ALREADY_CONFIRMED,
                    "This payment has already been settled.");
        }
        if (payment.getStatus() == PaymentStatus.REJECTED) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "A rejected payment cannot be confirmed; ask the student to pay again.");
        }

        SubscriptionDtos.PaymentView before = toView(payment);
        assertFeeMatch(payment.getSubscription(), request);
        payment.setAmount(request.amount());
        if (request.reference() != null && !request.reference().isBlank()) {
            payment.setReference(request.reference().trim());
        }
        if (request.notes() != null && !request.notes().isBlank()) {
            payment.setNotes(request.notes().trim());
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setVerifiedBy(actor.id());
        payment.setVerifiedAt(Instant.now());
        Payment saved = payments.save(payment);

        advanceSubscriptionToPaid(payment);
        auditService.record(AuditAction.PAYMENT_CONFIRM, "Payment", id, before, toView(saved));
        notifyStudent(saved);
        return toView(saved);
    }

    @Transactional
    public SubscriptionDtos.PaymentView reject(UUID id,
                                               SubscriptionDtos.PaymentRejectRequest request,
                                               CurrentUser actor) {
        Payment payment = require(id);
        if (payment.getStatus() != PaymentStatus.UNVERIFIED) {
            ErrorCode code = (payment.getStatus() == PaymentStatus.PAID
                    || payment.getStatus() == PaymentStatus.REFUNDED)
                    ? ErrorCode.PAYMENT_ALREADY_CONFIRMED
                    : ErrorCode.INVALID_STATE_TRANSITION;
            throw new ApiException(code, "Only unverified payments can be rejected.");
        }

        SubscriptionDtos.PaymentView before = toView(payment);
        payment.setStatus(PaymentStatus.REJECTED);
        payment.setNotes(request.notes().trim()); // rejection reason is shown to accounting
        payment.setRejectedBy(actor.id());
        payment.setRejectedAt(Instant.now());
        Payment saved = payments.save(payment);
        auditService.record(AuditAction.PAYMENT_REJECT, "Payment", id, before,
                SubscriptionService.MapSnap.of("reason", request.notes()));
        return toView(saved);
    }

    // -------------------------------------------------------------- helpers
    /**
     * Money discipline: when the subscription carries a snapshotted route fee,
     * the confirmed amount must match it. A justified exception (discount, fine)
     * is accepted only with written notes, leaving a full audit trail.
     */
    private void assertFeeMatch(Subscription subscription,
                                SubscriptionDtos.PaymentConfirmRequest request) {
        java.math.BigDecimal expected = subscription == null ? null : subscription.getFeeAmount();
        if (expected == null || request.amount() == null
                || expected.compareTo(request.amount()) == 0) {
            return;
        }
        if (request.notes() == null || request.notes().isBlank()) {
            throw new ApiException(ErrorCode.FEE_MISMATCH,
                    "Entered amount " + request.amount() + " differs from the official fee "
                            + expected + "; add notes justifying the difference.");
        }
    }

    /** PENDING_PAYMENT / PAYMENT_PENDING_VERIFICATION → PAID (API.md §7). */
    private void advanceSubscriptionToPaid(Payment payment) {
        Subscription subscription = payment.getSubscription();
        if (subscription == null) {
            return;
        }
        SubscriptionStatus status = subscription.getStatus();
        if (status == SubscriptionStatus.PENDING_PAYMENT
                || status == SubscriptionStatus.PAYMENT_PENDING_VERIFICATION) {
            subscription.setStatus(SubscriptionStatus.PAID);
        }
    }

    private void notifyStudent(Payment payment) {
        try {
            Student student = payment.getSubscription() == null
                    ? null : payment.getSubscription().getStudent();
            String email = student == null ? null : student.getEmail();
            if (email == null || email.isBlank()) {
                return;
            }
            String subject = "Your UEC transport payment was confirmed";
            String body = "<p>Hello,</p><p>Your payment of <b>" + payment.getAmount() + " "
                            + payment.getCurrency() + "</b> has been confirmed.</p>"
                            + "<p>University of East Capital — Transport</p>";
            edu.uec.utms.identity.User recipient = student.getUserId() != null
                    ? userRepository.findById(student.getUserId()).orElse(null) : null;
            if (recipient != null) {
                notificationService.persistAndSend(recipient,
                        edu.uec.utms.notify.NotificationTemplates.PAYMENT_CONFIRMED,
                        subject, body);
            } else {
                // profile without a login account: email only, nothing to file
                emailService.send(email, subject, body);
            }
        } catch (Exception e) {
            log.warn("Payment confirmation email failed: {}", e.getMessage());
        }
    }

    private Payment require(UUID id) {
        return payments.findByIdDetailed(id)
                .orElseThrow(() -> ApiException.notFound("Payment"));
    }

    private SubscriptionDtos.PaymentView toView(Payment p) {
        Subscription subscription = p.getSubscription();
        Student student = subscription == null ? null : subscription.getStudent();
        return new SubscriptionDtos.PaymentView(
                p.getId(),
                subscription == null ? null : subscription.getId(),
                student == null ? null : student.getId(),
                student == null ? null : student.getStudentNumber(),
                student == null ? null : student.getFullName(),
                subscription == null ? null : subscription.getRoute().getId(),
                subscription == null ? null : subscription.getRoute().getRouteName(),
                subscription == null || subscription.getSubscriptionPeriod() == null
                        ? null : subscription.getSubscriptionPeriod().getName(),
                p.getAmount(),
                p.getCurrency(),
                p.getReference(),
                p.getNotes(),
                subscription == null ? null : subscription.getFeeAmount(),
                p.getStatus(),
                p.getVerifiedBy(),
                p.getVerifiedAt(),
                p.getRejectedBy(),
                p.getRejectedAt(),
                p.getCreatedAt());
    }
}
