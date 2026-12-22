package edu.uec.utms.routing;

/** Trip lifecycle status (matches V1 schema CHECK). */
public enum TripStatus {
    SCHEDULED,
    BOARDING,
    IN_PROGRESS,
    ARRIVED,
    COMPLETED,
    CANCELLED
}