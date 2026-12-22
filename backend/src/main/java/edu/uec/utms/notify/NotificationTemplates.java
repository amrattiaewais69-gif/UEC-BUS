package edu.uec.utms.notify;

/** Sent notification template codes (spec §29 registry — extend, never rename). */
public final class NotificationTemplates {

    private NotificationTemplates() {}

    /** Boarding QR issued/rotated (password: none — image in body). */
    public static final String QR_ISSUED = "QR_ISSUED";

    /** Transport fee payment confirmed by accounting. */
    public static final String PAYMENT_CONFIRMED = "PAYMENT_CONFIRMED";

    /** Reserved: application approved/rejected (sent when wired). */
    public static final String APPLICATION_DECIDED = "APPLICATION_DECIDED";

    /** Reserved: trip cancelled/reassigned (sent when wired). */
    public static final String TRIP_CHANGED = "TRIP_CHANGED";
}
