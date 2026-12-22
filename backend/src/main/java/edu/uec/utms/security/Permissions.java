package edu.uec.utms.security;

/** Central permission code constants (DB seed must match exactly). */
public final class Permissions {

    private Permissions() {}

    public static final String USER_MANAGE = "USER_MANAGE";
    public static final String DIRECTORY_MANAGE = "DIRECTORY_MANAGE";
    public static final String STUDENT_VIEW = "STUDENT_VIEW";
    public static final String STUDENT_MANAGE = "STUDENT_MANAGE";
    public static final String EMPLOYEE_MANAGE = "EMPLOYEE_MANAGE";
    public static final String DRIVER_MANAGE = "DRIVER_MANAGE";
    public static final String BUS_MANAGE = "BUS_MANAGE";
    public static final String ROUTE_MANAGE = "ROUTE_MANAGE";
    public static final String TRIP_MANAGE = "TRIP_MANAGE";
    public static final String TRIP_MONITOR = "TRIP_MONITOR";
    public static final String TRIP_OPERATE = "TRIP_OPERATE";
    public static final String APPLICATION_REVIEW = "APPLICATION_REVIEW";
    public static final String SUBSCRIPTION_MANAGE = "SUBSCRIPTION_MANAGE";
    public static final String PAYMENT_VIEW = "PAYMENT_VIEW";
    public static final String PAYMENT_CONFIRM = "PAYMENT_CONFIRM";
    public static final String WAITING_LIST_MANAGE = "WAITING_LIST_MANAGE";
    public static final String QR_MANAGE = "QR_MANAGE";
    public static final String BOARDING_SCAN = "BOARDING_SCAN";
    public static final String REPORT_VIEW = "REPORT_VIEW";
    public static final String AUDIT_VIEW = "AUDIT_VIEW";
    public static final String SETTINGS_MANAGE = "SETTINGS_MANAGE";
    public static final String DASHBOARD_VIEW = "DASHBOARD_VIEW";

    public static final String[] ALL = {
            USER_MANAGE, DIRECTORY_MANAGE, STUDENT_VIEW, STUDENT_MANAGE, EMPLOYEE_MANAGE,
            DRIVER_MANAGE, BUS_MANAGE, ROUTE_MANAGE, TRIP_MANAGE, TRIP_MONITOR, TRIP_OPERATE,
            APPLICATION_REVIEW, SUBSCRIPTION_MANAGE, PAYMENT_VIEW, PAYMENT_CONFIRM,
            WAITING_LIST_MANAGE, QR_MANAGE, BOARDING_SCAN, REPORT_VIEW, AUDIT_VIEW,
            SETTINGS_MANAGE, DASHBOARD_VIEW
    };
}
