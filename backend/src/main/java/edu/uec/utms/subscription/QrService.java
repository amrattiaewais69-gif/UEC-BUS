package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.identity.User;
import edu.uec.utms.identity.UserRepository;
import edu.uec.utms.notify.NotificationService;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.RefreshTokenService;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Boarding QR credentials (spec §16): opaque tokens bound to a subscription,
 * stored as SHA-256 hashes. The raw token is revealed exactly once, at issue
 * time; every other surface exposes only metadata + token prefix.
 */
@Service
public class QrService {

    private static final Logger log = LoggerFactory.getLogger(QrService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final QrCredentialRepository credentialRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final QrImageService qrImageService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public QrService(QrCredentialRepository credentialRepository,
                     SubscriptionRepository subscriptionRepository,
                     StudentRepository studentRepository,
                     UserRepository userRepository,
                     QrImageService qrImageService,
                     NotificationService notificationService,
                     AuditService auditService) {
        this.credentialRepository = credentialRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.qrImageService = qrImageService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    public record IssueRequest(@NotNull UUID subscriptionId) {}

    public record RevokeRequest(String reason) {}

    /** Raw token is present only here — never persisted, never returned again. */
    public record IssueResponse(
            UUID credentialId, UUID subscriptionId, String tokenPrefix,
            String rawToken, String qrImageDataUrl, Instant expiresAt) {}

    public record CredentialResponse(
            UUID id, UUID subscriptionId, String studentName,
            String routeCode, String periodName, String tokenPrefix,
            String qrImageDataUrl,
            QrCredential.QrStatus status, Instant issuedAt, Instant expiresAt,
            Instant revokedAt, String revokedReason) {}

    @Transactional
    public IssueResponse issue(UUID subscriptionId) {
        CurrentUser actor = CurrentUser.require();
        Subscription sub = subscriptionRepository.findByIdDetailed(subscriptionId)
                .orElseThrow(() -> ApiException.notFound("Subscription"));
        if (sub.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new ApiException(ErrorCode.SUBSCRIPTION_NOT_ACTIVE,
                    "QR credentials can only be issued for ACTIVE subscriptions.");
        }
        User issuer = userRepository.findById(actor.id()).orElse(null);
        Minted minted = mint(sub, issuer);
        QrCredential cred = minted.credential();
        String qrImage = minted.image();
        for (QrCredential old : credentialRepository
                .findBySubscriptionIdAndStatusOrderByIssuedAtDesc(
                        subscriptionId, QrCredential.QrStatus.ACTIVE)) {
            if (old.getId().equals(cred.getId())) {
                continue;
            }
            old.setStatus(QrCredential.QrStatus.REPLACED);
            old.setRevokedAt(Instant.now());
            old.setRevokedReason("SUPERSEDED");
            old.setReplacedBy(cred);
            credentialRepository.save(old);
        }
        auditService.record(AuditAction.QR_GENERATE, "QrCredential", cred.getId(),
                null, Map.of("subscriptionId", subscriptionId.toString(),
                        "tokenPrefix", cred.getTokenPrefix()));
        sendQrEmail(sub, cred.getTokenPrefix(), minted.raw());
        return new IssueResponse(cred.getId(), subscriptionId, cred.getTokenPrefix(),
                minted.raw(), qrImage, cred.getExpiresAt());
    }

    @Transactional
    public CredentialResponse revoke(UUID credentialId, String reason) {
        CurrentUser.require();
        QrCredential cred = credentialRepository.findById(credentialId)
                .orElseThrow(() -> ApiException.notFound("QR credential"));
        if (cred.getStatus() != QrCredential.QrStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only ACTIVE credentials can be revoked.");
        }
        cred.setStatus(QrCredential.QrStatus.REVOKED);
        cred.setRevokedAt(Instant.now());
        cred.setRevokedReason(reason != null && !reason.isBlank() ? reason : "MANUAL_REVOKE");
        auditService.record(AuditAction.QR_REVOKE, "QrCredential", cred.getId(),
                Map.of("status", QrCredential.QrStatus.ACTIVE.name()),
                Map.of("status", QrCredential.QrStatus.REVOKED.name()));
        return toResponse(credentialRepository.save(cred));
    }

    @Transactional
    public IssueResponse rotate(UUID credentialId) {
        CurrentUser actor = CurrentUser.require();
        QrCredential old = credentialRepository.findById(credentialId)
                .orElseThrow(() -> ApiException.notFound("QR credential"));
        if (old.getStatus() != QrCredential.QrStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only ACTIVE credentials can be rotated.");
        }
        Subscription sub = subscriptionRepository.findByIdDetailed(
                old.getSubscription().getId()).orElseThrow(() -> ApiException.notFound("Subscription"));
        if (sub.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new ApiException(ErrorCode.SUBSCRIPTION_NOT_ACTIVE,
                    "QR credentials can only be issued for ACTIVE subscriptions.");
        }
        User issuer = userRepository.findById(actor.id()).orElse(null);
        Minted minted = mint(sub, issuer);
        QrCredential cred = minted.credential();
        old.setStatus(QrCredential.QrStatus.REVOKED);
        old.setRevokedAt(Instant.now());
        old.setRevokedReason("ROTATED");
        old.setReplacedBy(cred);
        credentialRepository.save(old);
        auditService.record(AuditAction.QR_ROTATE, "QrCredential", cred.getId(),
                Map.of("rotatedFrom", old.getId().toString()),
                Map.of("tokenPrefix", cred.getTokenPrefix()));
        String qrImage = minted.image();
        sendQrEmail(sub, cred.getTokenPrefix(), minted.raw());
        return new IssueResponse(cred.getId(), sub.getId(), cred.getTokenPrefix(),
                minted.raw(), qrImage, cred.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public CredentialResponse get(UUID credentialId) {
        QrCredential cred = credentialRepository.findById(credentialId)
                .orElseThrow(() -> ApiException.notFound("QR credential"));
        return toResponse(cred);
    }

    /** Current student's own active credential metadata (no secrets). */
    @Transactional(readOnly = true)
    public CredentialResponse myCredential() {
        CurrentUser actor = CurrentUser.require();
        Student student = studentRepository.findByUserId(actor.id())
                .orElseThrow(() -> ApiException.notFound("Student profile"));
        List<QrCredential> actives = credentialRepository.findActiveByStudentId(
                student.getId(), QrCredential.QrStatus.ACTIVE);
        if (actives.isEmpty()) {
            throw ApiException.notFound("Active QR credential");
        }
        return toResponse(actives.get(0));
    }

    // ------------------------------------------------------------------ internals

    private record Minted(QrCredential credential, String raw, String image) {}

    /** Mints + persists a credential; the raw token is hashed, never stored. */
    private Minted mint(Subscription sub, User issuer) {
        String raw = newRawToken();
        QrCredential cred = new QrCredential();
        cred.setSubscription(sub);
        cred.setTokenHash(RefreshTokenService.sha256(raw));
        cred.setTokenPrefix(raw.substring(0, 8));
        cred.setStatus(QrCredential.QrStatus.ACTIVE);
        cred.setIssuedAt(Instant.now());
        if (sub.getEndDate() != null) {
            cred.setExpiresAt(sub.getEndDate().atTime(23, 59, 59).atZone(ZoneOffset.UTC).toInstant());
        }
        cred.setIssuedBy(issuer);
        String image = qrImageService.toDataUrl(raw);
        cred.setQrImage(image);
        return new Minted(credentialRepository.save(cred), raw, image);
    }

    private static String newRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private CredentialResponse toResponse(QrCredential cred) {
        Subscription sub = cred.getSubscription();
        return new CredentialResponse(
                cred.getId(), sub.getId(), sub.getStudent().getFullName(),
                sub.getRoute().getRouteCode(), sub.getSubscriptionPeriod().getName(),
                cred.getTokenPrefix(), cred.getQrImage(),
                cred.getStatus(), cred.getIssuedAt(),
                cred.getExpiresAt(), cred.getRevokedAt(), cred.getRevokedReason());
    }

    private static final String QR_IMAGE_CID = "qrCode";

    private void sendQrEmail(Subscription sub, String tokenPrefix, String rawToken) {
        try {
            Student student = sub.getStudent();
            User recipient = student.getUserId() != null
                    ? userRepository.findById(student.getUserId()).orElse(null) : null;
            if (recipient == null) {
                log.info("QR issued for subscription {} but student has no user account; email skipped",
                        sub.getId());
                return;
            }
            String name = escape(student.getFullName());
            String route = escape(sub.getRoute().getRouteCode());
            String period = escape(sub.getSubscriptionPeriod().getName());
            String ref = escape(tokenPrefix);
            String subject = "Your UEC transport QR code";
            String body = """
                    <html><body style="font-family:Arial,sans-serif;color:#222;line-height:1.6;">
                    <p>University Bus Service<br/>Transportation Department</p>
                    <p>Dear %s,</p>
                    <p>Greetings from the University Transportation Department.</p>
                    <p>You have been successfully registered in the University Bus Service. To ensure an organized and smooth boarding process, the university uses a QR Code verification system for all students using the bus service.</p>
                    <p>Each student has a personal QR Code that must be presented to the bus driver before boarding.</p>
                    <p style="text-align:center;"><img src="cid:%s" alt="Boarding QR code" width="240" height="240"/></p>
                    <p style="text-align:center;">Route <b>%s</b> (%s) &middot; Ref <b>%s</b></p>
                    <p>Please keep this QR Code on your mobile phone or as a printed copy when using the bus.</p>
                    <p><b>Important Notice</b><br/>Each QR Code can only be used once per trip cycle.</p>
                    <p>Students are allowed:<br/>One ride in the morning trip cycle<br/>One ride in the afternoon / evening trip cycle<br/>Please do not share your QR Code with anyone. If your QR Code is used by another person, the system will consider it already used and you will not be able to board the bus for that trip.<br/>Best regards,<br/>Transportation Department<br/>University Administration</p>
                    <hr/>
                    <div dir="rtl" style="text-align:right;">
                    <p>عزيزي %s،</p>
                    <p>تحياتنا من إدارة النقل بالجامعة.</p>
                    <p>تم تسجيلكم بنجاح في خدمة باصات الجامعة. وقد تم تطبيق نظام التحقق باستخدام رمز QR لتنظيم عملية صعود الطلاب إلى الباص.</p>
                    <p>يرجى إظهار رمز QR الخاص بكم لسائق الباص قبل الصعود.</p>
                    <p style="text-align:center;"><img src="cid:%s" alt="رمز QR للصعود" width="240" height="240"/></p>
                    <p style="text-align:center;">خط <b>%s</b> (%s) &middot; مرجع <b>%s</b></p>
                    <p>تنبيه هام<br/>يمكن استخدام رمز QR مرة واحدة فقط في كل دورة رحلات.</p>
                    <p>يسمح لكل طالب بـ:<br/>رحلة واحدة في الدورة الصباحية<br/>رحلة واحدة في الدورة المسائية<br/>يرجى عدم مشاركة رمز QR الخاص بك مع أي شخص.<br/>مع تمنياتنا لكم برحلة آمنة ومريحة.<br/>إدارة النقل<br/>إدارة الجامعة</p>
                    </div>
                    </body></html>
                    """.formatted(name, QR_IMAGE_CID, route, period, ref,
                    name, QR_IMAGE_CID, route, period, ref);
            byte[] qrPng = qrImageService.toPngBytes(rawToken);
            // One send only: persisted history + inline-image mail together.
            notificationService.persistAndSendInline(recipient,
                    edu.uec.utms.notify.NotificationTemplates.QR_ISSUED, subject, body,
                    Map.of(QR_IMAGE_CID, qrPng));
        } catch (Exception e) {
            log.warn("QR email failed for subscription {}: {}", sub.getId(), e.toString());
        }
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
